// OAuth for MCP assistants. mcp:read can read /mcp. mcp:recipes can also save a recipe.
// mcp:shots can save a recipe and a shot. None of them can sync.
import { hash, random, validProof } from './core.js';
import { SESSION_TTL } from './access.js';

const CODE_TTL = 60_000;
const LOOPBACK = new Set(['localhost', '127.0.0.1', '::1']);
const BLOCKED_SCHEME = new Set(['file:', 'javascript:', 'data:', 'blob:', 'vbscript:', 'about:', 'chrome:', 'chrome-extension:']);

export function protectedResourceMetadata(origin) {
  return {
    resource: `${origin}/mcp`,
    authorization_servers: [origin],
    scopes_supported: ['mcp:read', 'mcp:recipes', 'mcp:shots'],
    bearer_methods_supported: ['header'],
  };
}

export function authorizationServerMetadata(origin) {
  return {
    issuer: origin,
    authorization_endpoint: `${origin}/oauth/authorize`,
    token_endpoint: `${origin}/oauth/token`,
    registration_endpoint: `${origin}/oauth/register`,
    response_types_supported: ['code'],
    grant_types_supported: ['authorization_code', 'refresh_token'],
    code_challenge_methods_supported: ['S256'],
    token_endpoint_auth_methods_supported: ['none'],
    scopes_supported: ['mcp:read', 'mcp:recipes', 'mcp:shots'],
  };
}

export function bearerChallenge(origin) {
  return `Bearer realm="coffee-dial", resource_metadata="${origin}/.well-known/oauth-protected-resource/mcp", scope="mcp:shots"`;
}

export function canonicalRedirect(value) {
  if (typeof value !== 'string' || value.length < 8 || value.length > 500 || /[\u0000-\u0020\\@]/.test(value)) return null;
  let url;
  try { url = new URL(value); } catch { return null; }
  if (url.username || url.password || url.hash || url.hostname.includes('%')) return null;
  const host = url.hostname.replace(/^\[|\]$/g, '');
  const loopback = LOOPBACK.has(host);
  if (url.protocol === 'http:' || url.protocol === 'https:') {
    if (loopback) return url.href;
    if (url.protocol !== 'https:' || /^\d+\.\d+\.\d+\.\d+$/.test(host)) return null;
    if (!/^[a-z0-9.-]+$/i.test(host) || !host.includes('.') || host.startsWith('.') || host.endsWith('.')) return null;
    return url.href;
  }
  if (BLOCKED_SCHEME.has(url.protocol) || !/^[a-z][a-z0-9+.-]{1,30}:$/.test(url.protocol)) return null;
  if (!url.host && !url.pathname.startsWith('/')) return null;
  return url.href;
}

export function redirectTarget(uri) {
  const url = new URL(uri);
  if (url.origin && url.origin !== 'null') return url.origin;
  return `${url.protocol}//${url.host}`;
}

export function normalizeRegistration(body) {
  if (!body || typeof body !== 'object' || Array.isArray(body)) return { error: 'invalid_client_metadata' };
  if (body.token_endpoint_auth_method != null && body.token_endpoint_auth_method !== 'none') return { error: 'invalid_client_metadata' };
  if (typeof body.client_secret === 'string' && body.client_secret) return { error: 'invalid_client_metadata' };
  const grants = body.grant_types ?? ['authorization_code', 'refresh_token'];
  if (!Array.isArray(grants) || grants.length < 1 || grants.some(grant => grant !== 'authorization_code' && grant !== 'refresh_token')) return { error: 'invalid_client_metadata' };
  const responses = body.response_types ?? ['code'];
  if (!Array.isArray(responses) || responses.length !== 1 || responses[0] !== 'code') return { error: 'invalid_client_metadata' };
  let clientName = 'MCP';
  if (body.client_name != null) {
    if (typeof body.client_name !== 'string' || body.client_name.length > 80 || /[\u0000-\u001f]/.test(body.client_name)) return { error: 'invalid_client_metadata' };
    clientName = body.client_name.trim() || 'MCP';
  }
  if (!Array.isArray(body.redirect_uris) || body.redirect_uris.length < 1 || body.redirect_uris.length > 4) return { error: 'invalid_redirect_uri' };
  const redirectUris = body.redirect_uris.map(canonicalRedirect);
  if (redirectUris.some(uri => !uri) || new Set(redirectUris).size !== redirectUris.length) return { error: 'invalid_redirect_uri' };
  return { clientName, redirectUris };
}

export function publicRegistration(client) {
  return {
    client_id: client.clientId,
    client_name: client.clientName,
    redirect_uris: client.redirectUris,
    grant_types: ['authorization_code', 'refresh_token'],
    response_types: ['code'],
    token_endpoint_auth_method: 'none',
    scope: 'mcp:read mcp:recipes mcp:shots',
  };
}

export function buildAuthorization(url, origin, client) {
  if (!client?.clientId || url.searchParams.get('client_id') !== client.clientId || !Array.isArray(client.redirectUris)) return { error: 'invalid_client' };
  const responseType = url.searchParams.get('response_type');
  if (responseType !== 'code') return { error: responseType ? 'unsupported_response_type' : 'invalid_request' };
  if (url.searchParams.get('code_challenge_method') !== 'S256' || !validProof(url.searchParams.get('code_challenge'))) return { error: 'invalid_request' };
  const redirectUri = canonicalRedirect(url.searchParams.get('redirect_uri'));
  if (!redirectUri || !client.redirectUris.includes(redirectUri)) return { error: 'invalid_request' };
  if (url.searchParams.get('resource') !== `${origin}/mcp`) return { error: 'invalid_target' };
  const scope = url.searchParams.get('scope');
  const granted = grantedScope(scope);
  if (scope != null && scope !== '' && !granted) return { error: 'invalid_scope' };
  const state = url.searchParams.get('state');
  if (state != null && state.length > 512) return { error: 'invalid_request' };
  return {
    redirectUri,
    oauth: { clientId: client.clientId, redirectUri, codeChallenge: url.searchParams.get('code_challenge'), state: state || null, resource: `${origin}/mcp`, scope: granted },
  };
}

export function grantedScope(requested) {
  if (requested == null || requested === '') return 'mcp:shots';
  const items = String(requested).split(/ +/).filter(Boolean);
  if (items.some(item => item !== 'mcp:read' && item !== 'mcp:recipes' && item !== 'mcp:shots')) return null;
  if (items.includes('mcp:shots')) return 'mcp:shots';
  return items.includes('mcp:recipes') ? 'mcp:recipes' : 'mcp:read';
}

function knownScope(value) {
  return value === 'mcp:read' || value === 'mcp:recipes' || value === 'mcp:shots' ? value : 'mcp:read';
}

export function googleAuthorizationUrl(env, state, nonce, codeChallenge) {
  const google = new URL('https://accounts.google.com/o/oauth2/v2/auth');
  google.search = new URLSearchParams({
    client_id: env.GOOGLE_CLIENT_ID, redirect_uri: `${env.PUBLIC_ORIGIN}/google/callback`, response_type: 'code',
    scope: 'openid email profile', state, nonce, code_challenge: codeChallenge, code_challenge_method: 'S256', prompt: 'select_account',
  }).toString();
  return google;
}

export function consentPage(copy, clientName, target, state, scope) {
  const name = escapeHtml(clientName || copy.assistant);
  const where = escapeHtml(target);
  return `<p>${copy.consent(name, where, scope)}</p><p><a href="/oauth/continue?state=${encodeURIComponent(state)}">${escapeHtml(copy.continueGoogle)}</a></p>`;
}

export async function completeMcpLogin(result, hooks, now = Date.now()) {
  const redirectUri = canonicalRedirect(result?.oauth?.redirectUri);
  if (!redirectUri) return { error: 'invalid_redirect' };
  if (result.error || typeof result.oauth.user?.email !== 'string' || typeof result.oauth.user?.id !== 'string') {
    await hooks.forget();
    const error = result.error === 'cancelled' ? 'access_denied' : 'server_error';
    return { redirect: redirectWith(redirectUri, { error, state: result.oauth.state }) };
  }
  const code = random();
  await hooks.issueCode(code, {
    clientId: result.oauth.clientId,
    redirectUri,
    codeChallenge: result.oauth.codeChallenge,
    resource: result.oauth.resource,
    user: profile(result.oauth.user),
    scope: knownScope(result.oauth.scope),
    expires: now + CODE_TTL,
  });
  await hooks.forget();
  return { redirect: redirectWith(redirectUri, { code, state: result.oauth.state }) };
}

export async function handleRegister(request, env, call) {
  const body = await readJson(request);
  if (body.error) return { status: 400, body: { error: 'invalid_request' } };
  const draft = normalizeRegistration(body.value);
  if (draft.error) return { status: 400, body: { error: draft.error } };
  const client = { clientId: random(), clientName: draft.clientName, redirectUris: draft.redirectUris };
  await call(env, `oauth_client_${client.clientId}`, 'oauth_client_put', client);
  return { status: 201, body: publicRegistration(client) };
}

export async function handleToken(request, env, call) {
  const form = await readForm(request);
  if (form.error) return { status: 400, body: { error: 'invalid_request' } };
  if (typeof form.client_secret === 'string' && form.client_secret) return { status: 400, body: { error: 'invalid_client' } };
  if (form.grant_type === 'authorization_code') return finishToken(env, call, await redeemCode(form, env, call));
  if (form.grant_type === 'refresh_token') return finishToken(env, call, await redeemRefresh(form, env, call));
  return { status: 400, body: { error: 'unsupported_grant_type' } };
}

export async function takeStored(storage, key, expected, now) {
  return storage.transaction(async tx => {
    const record = await tx.get(key);
    if (!record || record.expires <= now) {
      if (record) await tx.delete(key);
      return null;
    }
    await tx.delete(key);
    if (tx.deleteAlarm) await tx.deleteAlarm();
    return matches(key, record, expected) ? record : null;
  });
}

export function emailAllowed(email, env) {
  if (typeof email !== 'string' || typeof env.ALLOWED_EMAILS !== 'string') return false;
  return env.ALLOWED_EMAILS.split(',').map(item => item.trim().toLowerCase()).includes(email.trim().toLowerCase());
}

async function finishToken(env, call, redeemed) {
  if (redeemed.error) return { status: 400, body: { error: redeemed.error } };
  if (!emailAllowed(redeemed.user.email, env)) return { status: 400, body: { error: 'access_denied' } };
  const client = await call(env, `oauth_client_${redeemed.clientId}`, 'oauth_client_get', {});
  if (!client || client.clientId !== redeemed.clientId) return { status: 400, body: { error: 'invalid_grant' } };
  if (redeemed.redirectUri && !client.redirectUris?.includes(redeemed.redirectUri)) return { status: 400, body: { error: 'invalid_grant' } };
  return { status: 200, body: await issueAssistantTokens(env, redeemed.user, redeemed.clientId, `${env.PUBLIC_ORIGIN}/mcp`, call, knownScope(redeemed.scope)) };
}

async function redeemCode(form, env, call) {
  if (!validProof(form.code) || !validProof(form.client_id)) return { error: 'invalid_grant' };
  const redirectUri = canonicalRedirect(form.redirect_uri);
  const verifierOk = typeof form.code_verifier === 'string' && /^[A-Za-z0-9_-]{43,128}$/.test(form.code_verifier);
  const record = await call(env, `oauth_code_${await hash(form.code)}`, 'oauth_code_take', {
    clientId: form.client_id,
    redirectUri: redirectUri || '',
    codeChallenge: verifierOk ? await hash(form.code_verifier) : '',
    resource: form.resource,
  });
  if (!record?.user || record.clientId !== form.client_id) return { error: 'invalid_grant' };
  return { user: record.user, clientId: record.clientId, redirectUri: record.redirectUri, scope: record.scope };
}

async function redeemRefresh(form, env, call) {
  if (!validProof(form.refresh_token) || !validProof(form.client_id)) return { error: 'invalid_grant' };
  const record = await call(env, `oauth_refresh_${await hash(form.refresh_token)}`, 'oauth_refresh_take', {
    clientId: form.client_id, resource: form.resource,
  });
  if (!record?.user || record.clientId !== form.client_id) return { error: 'invalid_grant' };
  return { user: record.user, clientId: record.clientId, scope: record.scope };
}

async function issueAssistantTokens(env, user, clientId, resource, call, scope = 'mcp:read', now = Date.now()) {
  const access = `cd.${random()}`;
  const refresh = random();
  const refreshId = await hash(refresh);
  const account = profile(user);
  await call(env, `access_${await hash(access)}`, 'access_create', { user: account, scope, refreshId });
  await call(env, `oauth_refresh_${refreshId}`, 'oauth_refresh_put', { user: account, clientId, resource, scope, expires: now + SESSION_TTL });
  return { access_token: access, token_type: 'Bearer', expires_in: SESSION_TTL / 1000, refresh_token: refresh, scope };
}

export function storedProfile(user) {
  if (!user || typeof user.id !== 'string' || user.id.length < 1 || user.id.length > 200 || typeof user.email !== 'string' || user.email.length < 3 || user.email.length > 320) return null;
  return profile(user);
}

function profile(user) {
  return {
    id: user.id,
    email: user.email,
    displayName: typeof user.displayName === 'string' ? user.displayName.slice(0, 200) : null,
    provider: user.provider === 'apple' ? 'apple' : 'google',
  };
}

function matches(key, record, expected) {
  if (!expected || record.clientId !== expected.clientId || record.resource !== expected.resource) return false;
  if (key === 'oauth_code') return record.redirectUri === expected.redirectUri && record.codeChallenge === expected.codeChallenge;
  return true;
}

function redirectWith(uri, params) {
  const url = new URL(uri);
  for (const [key, value] of Object.entries(params)) if (value != null && value !== '') url.searchParams.set(key, value);
  return url.href;
}

function escapeHtml(value) {
  return String(value).replace(/[&<>"']/g, char => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[char]));
}

async function readJson(request) {
  const type = request.headers.get('Content-Type') || '';
  if (!type.includes('application/json')) return { error: 'invalid_request' };
  const text = await readBounded(request);
  if (text == null) return { error: 'invalid_request' };
  try { return { value: JSON.parse(text) }; } catch { return { error: 'invalid_request' }; }
}

async function readForm(request) {
  const type = request.headers.get('Content-Type') || '';
  if (!type.includes('application/x-www-form-urlencoded')) return { error: 'invalid_request' };
  const text = await readBounded(request);
  if (text == null) return { error: 'invalid_request' };
  return Object.fromEntries(new URLSearchParams(text));
}

async function readBounded(request) {
  const declared = Number.parseInt(request.headers.get('Content-Length') || '0', 10);
  if (Number.isFinite(declared) && declared > 20_000) return null;
  const text = await request.text();
  if (new TextEncoder().encode(text).byteLength > 20_000) return null;
  return text;
}
