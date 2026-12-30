import { photoRequest } from './photos.js';
export { AdminDirectory } from './admin.js';
import { ServiceError, serviceError } from './errors.js';
import { createAccess, readAccess } from './access.js';
import { emptyBackup, emptySync, updateSync, seedLegacy } from './sync.js';
import { loginDestination, callbackDestination } from './returns.js';
import { DurableObject } from 'cloudflare:workers';
import { Session, random, hash, validProof, verifySyncToken } from './core.js';
import { handleMcp } from './mcp.js';
import { authorizationServerMetadata, bearerChallenge, buildAuthorization, canonicalRedirect, completeMcpLogin, consentPage, googleAuthorizationUrl, handleRegister, handleToken, protectedResourceMetadata, redirectTarget, storedProfile, takeStored } from './oauth.js';
import { DEFAULT_CONFIG, parseConfigPatch, parseEvent, publicConfig } from './telemetry.js';

const corsHeaders = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
  'Access-Control-Allow-Headers': 'Content-Type, Authorization, Accept, Mcp-Protocol-Version',
  'Access-Control-Expose-Headers': 'WWW-Authenticate'
};

const headers = {
  ...corsHeaders,
  'Cache-Control': 'no-store',
  'Referrer-Policy': 'no-referrer',
  'X-Content-Type-Options': 'nosniff',
  'Content-Security-Policy': "default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'"
};

const json = (value, status = 200, extra = {}) => new Response(JSON.stringify(value), { status, headers: { ...headers, 'Content-Type': 'application/json', ...extra } });
const html = (body, status = 200, extra = {}, lang = 'es') => new Response(`<!doctype html><html lang="${lang}"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>Coffee Dial</title><body><h1>Coffee Dial</h1>${body}</body></html>`, { status, headers: { ...headers, 'Content-Type': 'text/html; charset=utf-8', ...extra } });
const pageCopy = request => {
  const first = (request.headers.get('Accept-Language') || '').split(',')[0].trim().toLowerCase();
  const en = first.startsWith('en');
  return en ? {
    lang: 'en',
    home: 'Coffee Dial sign-in. Sign in from the app.',
    unconfigured: 'Web sign-in is not set up yet. Go back to the app.',
    confirmed: 'Access confirmed.',
    incomplete: 'Sign-in was not completed.',
    back: 'Back to Coffee Dial',
    expired: 'This attempt expired or is not valid. Go back to Coffee Dial and sign in again.',
    assistant: 'An assistant',
    continueGoogle: 'Continue with Google',
    consent: (name, target, scope) => scope === 'mcp:read'
      ? `${name} wants to read your synced Coffee Dial diary. It can only read it. Access returns to ${target}.`
      : scope === 'mcp:recipes'
        ? `${name} wants to read your synced Coffee Dial diary and save recipes. Shots and coffees stay as they are. Access returns to ${target}.`
        : `${name} wants to read your synced Coffee Dial diary and save recipes and shots. Coffees and equipment stay as they are. Access returns to ${target}.`
  } : {
    lang: 'es',
    home: 'Servicio de acceso de Coffee Dial. Iniciá sesión desde la app.',
    unconfigured: 'El acceso web todavía no está configurado. Volvé a la app.',
    confirmed: 'Acceso confirmado.',
    incomplete: 'No se completó el acceso.',
    back: 'Volver a Coffee Dial',
    expired: 'Este intento venció o no es válido. Volvé a Coffee Dial e iniciá sesión nuevamente.',
    assistant: 'Un asistente',
    continueGoogle: 'Continuar con Google',
    consent: (name, target, scope) => scope === 'mcp:read'
      ? `${name} quiere leer tu diario sincronizado de Coffee Dial. Solo puede leerlo. El acceso vuelve a ${target}.`
      : scope === 'mcp:recipes'
        ? `${name} quiere leer tu diario sincronizado de Coffee Dial y guardar recetas. Las extracciones y los cafés quedan como están. El acceso vuelve a ${target}.`
        : `${name} quiere leer tu diario sincronizado de Coffee Dial y guardar recetas y extracciones. Los cafés y el equipo quedan como están. El acceso vuelve a ${target}.`
  };
};
const cookieName = state => `__Host-coffee-${state}`;
const cookie = (state, value, maxAge) => `${cookieName(state)}=${value}; Path=/; Secure; HttpOnly; SameSite=Lax; Max-Age=${maxAge}`;

async function boundedJson(request, maxBytes = 100_000) {
  const length = Number.parseInt(request.headers.get('Content-Length') || '0', 10);
  if (Number.isFinite(length) && length > maxBytes) throw new Error('payload_too_large');
  const reader = request.body?.getReader();
  if (!reader) throw new Error('invalid');
  let bytes = 0; const chunks = [];
  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    bytes += value.byteLength;
    if (bytes > maxBytes) throw new Error('payload_too_large');
    chunks.push(value);
  }
  const merged = new Uint8Array(bytes);
  let offset = 0;
  for (const chunk of chunks) { merged.set(chunk, offset); offset += chunk.byteLength; }
  return JSON.parse(new TextDecoder().decode(merged));
}

async function call(env, id, method, body) {
  const ns = env.SESSIONS.idFromName(id);
  const response = await env.SESSIONS.get(ns).fetch('https://internal/do', {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ method, body }),
  });
  if (!response.ok) {
    const data = await response.json().catch(() => ({}));
    throw new ServiceError(data.error || 'service_unavailable', response.status);
  }
  return response.json();
}

async function recordAdmin(env, user, document) {
  if (!env.ADMIN_DIRECTORY) return;
  try { await env.ADMIN_DIRECTORY.getByName('directory-v1').record(user, document); }
  catch { console.warn(JSON.stringify({ event: 'admin_index_delayed' })); }
}

export class LoginAttempt extends DurableObject {
  async fetch(request) {
    try {
    const url = new URL(request.url);
    const input = await request.json();
    const method = input.method || url.pathname.slice(1);
    const body = input.body || input;
    if (method === 'init') return json(await new Session(this.ctx.storage, this.env).init(body));
    if (method === 'callback') return json(await new Session(this.ctx.storage, this.env).callback(body));
    if (method === 'consume') return json(await new Session(this.ctx.storage, this.env).consume(body));
    if (method === 'access_create') { await createAccess(this.ctx.storage, body.user, Date.now(), body.scope ?? null, body.refreshId ?? null); return json({ ok: true }); }
    if (method === 'access_read') return json(await readAccess(this.ctx.storage));
    if (method === 'access_revoke') {
      const access = await this.ctx.storage.get('access');
      await this.ctx.storage.deleteAll();
      return json({ ok: true, refreshId: access?.refreshId || null });
    }
    if (method === 'sync_read') return json(await this.ctx.storage.get('sync_v2') || emptySync());
    if (method === 'sync_write') return json(await updateSync(this.ctx.storage, body));
    if (method === 'sync_seed') return json(await seedLegacy(this.ctx.storage, body.backup));
    if (method === 'legacy_read') return json({ data: await this.ctx.storage.get('user_sync_data') || await this.ctx.storage.get('backup_v1') || null });
    if (method === 'oauth_pending') return json(await new Session(this.ctx.storage, this.env).pending(body));
    if (method === 'oauth_forget') { await this.ctx.storage.deleteAll(); return json({ ok: true }); }
    if (method === 'oauth_client_get') return json(await this.ctx.storage.get('oauth_client') || null);
    if (method === 'oauth_client_put') {
      const uris = Array.isArray(body.redirectUris) ? body.redirectUris.map(canonicalRedirect) : [];
      const clientName = typeof body.clientName === 'string' && body.clientName.length <= 80 ? body.clientName : 'MCP';
      if (!validProof(body.clientId) || uris.length < 1 || uris.length > 4 || uris.some(uri => !uri) || new Set(uris).size !== uris.length) return json({ error: 'invalid' }, 400);
      await this.ctx.storage.put('oauth_client', { clientId: body.clientId, clientName, redirectUris: uris });
      return json({ ok: true });
    }
    if (method === 'oauth_code_put') {
      const redirectUri = canonicalRedirect(body?.redirectUri);
      const user = storedProfile(body?.user);
      const scope = body.scope == null ? 'mcp:read' : body.scope;
      if (!validProof(body?.codeChallenge) || !validProof(body?.clientId) || !redirectUri || typeof body?.resource !== 'string' || body.resource.length > 300 || !user || !Number.isFinite(body?.expires) || (scope !== 'mcp:read' && scope !== 'mcp:recipes' && scope !== 'mcp:shots')) return json({ error: 'invalid' }, 400);
      await this.ctx.storage.put('oauth_code', { clientId: body.clientId, redirectUri, codeChallenge: body.codeChallenge, resource: body.resource, user, scope, expires: body.expires });
      await this.ctx.storage.setAlarm(body.expires);
      return json({ ok: true });
    }
    if (method === 'oauth_code_take') return json(await takeStored(this.ctx.storage, 'oauth_code', body, Date.now()));
    if (method === 'oauth_refresh_put') {
      const user = storedProfile(body?.user);
      const scope = body.scope == null ? 'mcp:read' : body.scope;
      if (!validProof(body?.clientId) || typeof body?.resource !== 'string' || !user || !Number.isFinite(body?.expires) || (scope !== 'mcp:read' && scope !== 'mcp:recipes' && scope !== 'mcp:shots')) return json({ error: 'invalid' }, 400);
      await this.ctx.storage.put('oauth_refresh', { clientId: body.clientId, resource: body.resource, user, scope, expires: body.expires });
      await this.ctx.storage.setAlarm(body.expires);
      return json({ ok: true });
    }
    if (method === 'oauth_refresh_take') return json(await takeStored(this.ctx.storage, 'oauth_refresh', body, Date.now()));
    return json({ error: 'invalid_method' }, 400);
    } catch (error) {
      const failure = serviceError(error);
      return json({ error: failure.message }, failure.status);
    }
  }
  async alarm() {
    await this.ctx.storage.transaction(async tx => {
      if (await tx.get('session')) await tx.delete('session');
      const access = await tx.get('access');
      if (access && access.expires <= Date.now()) await tx.delete('access');
      else if (access) await tx.setAlarm(access.expires);
      for (const key of ['oauth_code', 'oauth_refresh']) {
        const record = await tx.get(key);
        if (record?.expires <= Date.now()) await tx.delete(key);
      }
    });
  }
}

export default {
  async fetch(request, env) {
    if (request.method === 'OPTIONS') {
      return new Response(null, { status: 204, headers });
    }

    const url = new URL(request.url);
    if (url.origin !== env.PUBLIC_ORIGIN) return json({ error: 'wrong_origin' }, 400);
    if (url.pathname === '/.well-known/oauth-protected-resource' || url.pathname === '/.well-known/oauth-protected-resource/mcp') {
      if (request.method !== 'GET') return json({ error: 'method_not_allowed' }, 405);
      return json(protectedResourceMetadata(env.PUBLIC_ORIGIN));
    }
    if (url.pathname === '/.well-known/oauth-authorization-server' || url.pathname === '/.well-known/oauth-authorization-server/mcp') {
      if (request.method !== 'GET') return json({ error: 'method_not_allowed' }, 405);
      return json(authorizationServerMetadata(env.PUBLIC_ORIGIN));
    }
    if (url.pathname === '/oauth/register' || url.pathname === '/oauth/token') {
      if (request.method !== 'POST') return json({ error: 'method_not_allowed' }, 405);
      const ip = request.headers.get('CF-Connecting-IP') || 'local';
      if (!(await env.RATE_LIMITER.limit({ key: ip })).success) return json({ error: 'too_many_requests' }, 429);
      try {
        const result = url.pathname === '/oauth/register' ? await handleRegister(request, env, call) : await handleToken(request, env, call);
        return json(result.body, result.status);
      } catch { return json({ error: 'server_error' }, 500); }
    }
    if (url.pathname === '/health' && request.method === 'GET') return json({ status: env.GOOGLE_CLIENT_SECRET ? 'ready' : 'not_configured' });
    if (url.pathname === '/api/config') {
      if (request.method !== 'GET') return json({ error: 'method_not_allowed' }, 405);
      if (!env.ADMIN_DIRECTORY) return json(DEFAULT_CONFIG);
      try { return json(publicConfig(await env.ADMIN_DIRECTORY.getByName('directory-v1').readConfig())); }
      catch { return json(DEFAULT_CONFIG); }
    }
    if (url.pathname === '/api/events') {
      if (request.method !== 'POST') return json({ error: 'method_not_allowed' }, 405);
      const ip = request.headers.get('CF-Connecting-IP') || 'local';
      if (env.RATE_LIMITER && !(await env.RATE_LIMITER.limit({ key: `events:${ip}` })).success) return json({ error: 'too_many_requests' }, 429);
      try {
        const event = parseEvent(await boundedJson(request, 200));
        if (!event) return json({ error: 'invalid' }, 400);
        if (env.ADMIN_DIRECTORY) await env.ADMIN_DIRECTORY.getByName('directory-v1').recordEvent(event.name, event.variant);
        return json({ ok: true });
      } catch { return json({ error: 'invalid' }, 400); }
    }
    if (url.pathname === '/' && request.method === 'GET') {
      const copy = pageCopy(request);
      return html(`<p>${copy.home}</p>`, 200, {}, copy.lang);
    }
    if (url.pathname === '/mcp' || url.pathname === '/api/session' || url.pathname === '/api/sync' || url.pathname === '/api/logout' || url.pathname.startsWith('/api/admin/') || url.pathname.startsWith('/api/photos/')) {
      const unauthorized = () => json({ error: 'unauthorized' }, 401, url.pathname === '/mcp' ? { 'WWW-Authenticate': bearerChallenge(env.PUBLIC_ORIGIN) } : {});
      const bearer = request.headers.get('Authorization') || '';
      if (!bearer.startsWith('Bearer ') || bearer.length > 16384) return unauthorized();
      const token = bearer.slice(7);
      let user;
      try {
        user = token.startsWith('cd.') && validProof(token.slice(3))
          ? await call(env, `access_${await hash(token)}`, 'access_read', {})
          : await verifySyncToken(token, env);
        if (!user || typeof user.email !== 'string') return unauthorized();
      } catch (error) {
        const unavailable = error instanceof ServiceError && error.status >= 500 ||
          error?.code === 'ERR_JWKS_TIMEOUT' || error instanceof TypeError;
        if (unavailable) return json({ error: 'provider_unavailable' }, 503);
        return unauthorized();
      }
      const assistant = user.scope === 'mcp:read' || user.scope === 'mcp:recipes' || user.scope === 'mcp:shots';
      if (user.scope != null && !assistant) return unauthorized();
      if (assistant && url.pathname !== '/mcp' && !(url.pathname === '/api/logout' && request.method === 'POST')) {
        return json({ error: 'insufficient_scope' }, 403);
      }
      if (url.pathname === '/mcp') {
        const normalizedEmail = user.email.trim().toLowerCase();
        const emailHash = await hash(normalizedEmail);
        const account = `sync_v2_email_${emailHash}`;
        try {
          return await handleMcp(request, () => call(env, account, 'sync_read', {}), {
            json,
            accepted: () => new Response(null, { status: 202, headers }),
          }, {
            canSave: user.scope === 'mcp:recipes' || user.scope === 'mcp:shots',
            canSaveShots: user.scope === 'mcp:shots',
            write: async (backup, baseRevision) => {
              const result = await call(env, account, 'sync_write', { protocol: 2, baseRevision, backup });
              if (!result.conflict) await recordAdmin(env, user, result);
              return result;
            },
          });
        } catch (error) {
          const failure = serviceError(error);
          return json({ error: failure.message }, failure.status);
        }
      }
      if (url.pathname.startsWith('/api/photos/')) {
        return photoRequest(request, env, user, url.pathname.slice('/api/photos/'.length), json, boundedJson);
      }
      if (url.pathname === '/api/session') {
        if (request.method === 'GET') return json(user);
        if (request.method !== 'POST') return json({ error: 'method_not_allowed' }, 405);
        // Only a freshly verified provider token can create another long-lived session.
        if (token.startsWith('cd.')) return json({ error: 'provider_token_required' }, 400);
        const ip = request.headers.get('CF-Connecting-IP') || 'local';
        if (!(await env.RATE_LIMITER.limit({ key: ip })).success) return json({ error: 'too_many_requests' }, 429);
        const syncToken = `cd.${random()}`;
        await call(env, `access_${await hash(syncToken)}`, 'access_create', { user });
        return json({ ...user, syncToken });
      }
      if (url.pathname === '/api/logout' && request.method === 'POST') {
        if (token.startsWith('cd.')) {
          const revoked = await call(env, `access_${await hash(token)}`, 'access_revoke', {});
          if (revoked.refreshId) await call(env, `oauth_refresh_${revoked.refreshId}`, 'oauth_forget', {});
        }
        return json({ ok: true });
      }
      if (url.pathname.startsWith('/api/admin/')) {
        const configWrite = url.pathname === '/api/admin/config' && request.method === 'POST';
        if (request.method !== 'GET' && !configWrite) return json({ error: 'method_not_allowed' }, 405);
        try {
          const directory = env.ADMIN_DIRECTORY.getByName('directory-v1');
          const allowed = await directory.authorize(user);
          if (url.pathname === '/api/admin/access') return json({ allowed });
          if (!allowed) return json({ error: 'forbidden' }, 403);
          if (url.pathname === '/api/admin/analytics') return json(await directory.analytics());
          if (url.pathname === '/api/admin/config' && request.method === 'GET') return json(publicConfig(await directory.readConfig()));
          if (configWrite) {
            const patch = parseConfigPatch(await boundedJson(request, 200));
            if (!patch) return json({ error: 'invalid' }, 400);
            return json(publicConfig(await directory.writeConfig(patch)));
          }
          if (url.pathname === '/api/admin/overview') {
            const after = url.searchParams.get('after') || '';
            if (after.length > 512) return json({ error: 'invalid' }, 400);
            return json(await directory.overview(after));
          }
          if (url.pathname === '/api/admin/account') {
            const subject = url.searchParams.get('subject') || '';
            if (!subject || subject.length > 512) return json({ error: 'invalid' }, 400);
            const accountInfo = await directory.account(subject);
            if (!accountInfo) return json({ error: 'not_found' }, 404);
            const emailHash = accountInfo.email ? await hash(accountInfo.email.trim().toLowerCase()) : '';
            let document = emailHash ? await call(env, `sync_v2_email_${emailHash}`, 'sync_read', {}) : { revision: 0, backup: emptyBackup() };
            if (document.revision === 0) {
              const identities = await directory.subjectsByEmail(accountInfo.email);
              for (const identity of identities) {
                const legacy = await call(env, `sync_v2_google_${identity.subject}`, 'sync_read', {});
                if (legacy.revision > 0) { document = legacy; break; }
              }
            }
            return json({ account: accountInfo, revision: document.revision,
              beans: document.backup.beans, shots: document.backup.shots });
          }
          return json({ error: 'not_found' }, 404);
        } catch { return json({ error: 'admin_unavailable' }, 503); }
      }
      const normalizedEmail = user.email.trim().toLowerCase();
      const emailHash = await hash(normalizedEmail);
      const account = `sync_v2_email_${emailHash}`;
      try {
        if (request.method === 'GET') {
          let document = await call(env, account, 'sync_read', {});
          if (document.revision === 0) {
            // Check legacy google namespace sync_v2_google_${user.id} first
            let googleLegacy = await call(env, `sync_v2_google_${user.id}`, 'sync_read', {});
            if (googleLegacy.revision > 0 && googleLegacy.backup?.shots?.length > 0) {
              document = await call(env, account, 'sync_seed', { backup: googleLegacy.backup });
            } else {
              // Look up all subjects for this email in AdminDirectory
              let foundLegacy = false;
              if (env.ADMIN_DIRECTORY) {
                try {
                  const directory = env.ADMIN_DIRECTORY.getByName('directory-v1');
                  const subjects = await directory.subjectsByEmail(normalizedEmail);
                  for (const sub of subjects) {
                    if (sub.subject === user.id) continue;
                    const subLegacy = await call(env, `sync_v2_google_${sub.subject}`, 'sync_read', {});
                    if (subLegacy.revision > 0 && subLegacy.backup?.shots?.length > 0) {
                      document = await call(env, account, 'sync_seed', { backup: subLegacy.backup });
                      foundLegacy = true;
                      break;
                    }
                  }
                } catch {}
              }
              if (!foundLegacy && document.revision === 0 && normalizedEmail) {
                // Check legacy email namespace sync_${normalizedEmail}
                const legacy = await call(env, `sync_${normalizedEmail}`, 'legacy_read', {});
                if (legacy.data) document = await call(env, account, 'sync_seed', { backup: JSON.parse(legacy.data) });
              }
            }
          }
          await recordAdmin(env, user, document);
          return json(document);
        }
        if (request.method === 'POST') {
          const input = await boundedJson(request, 1500000);
          for (const bean of [...(input.backup?.beans || []), ...(input.backup?.cups || [])]) {
            if (bean.photo != null) {
              if (!/^[a-f0-9-]{36}$/.test(bean.photo.id) || !env.PHOTOS ||
                  !(await env.PHOTOS.head(`${emailHash}/${bean.photo.id}`))) return json({ error: 'photo_missing' }, 400);
            }
          }
          const result = await call(env, account, 'sync_write', input);
          if (!result.conflict) await recordAdmin(env, user, result);
          return json(result, result.conflict ? 409 : 200);
        }
        return json({ error: 'method_not_allowed' }, 405);
      } catch (error) {
        const failure = serviceError(error);
        console.warn(JSON.stringify({ event: 'sync_rejected', code: failure.message, status: failure.status }));
        return json({ error: failure.message }, failure.status);
      }
    }

    if (!env.GOOGLE_CLIENT_SECRET) {
      const copy = pageCopy(request);
      return html(`<p>${copy.unconfigured}</p>`, 503, {}, copy.lang);
    }

    try {
      const ip = request.headers.get('CF-Connecting-IP') || 'local';
      if (!(await env.RATE_LIMITER.limit({ key: ip })).success) return json({ error: 'too_many_requests' }, 429);
      if (url.pathname === '/oauth/authorize' && request.method === 'GET') {
        const clientId = url.searchParams.get('client_id') || '';
        if (!validProof(clientId)) return json({ error: 'invalid_request' }, 400);
        const client = await call(env, `oauth_client_${clientId}`, 'oauth_client_get', {});
        const built = buildAuthorization(url, env.PUBLIC_ORIGIN, client);
        if (built.error) return json({ error: built.error }, 400);
        const state = random(), browser = random();
        await call(env, state, 'init', {
          challenge: random(), appState: random(), browserHash: await hash(browser), platform: 'mcp', returnTo: built.redirectUri, oauth: built.oauth,
        });
        const copy = pageCopy(request);
        return html(consentPage(copy, client.clientName, redirectTarget(built.redirectUri), state, built.oauth.scope), 200, { 'Set-Cookie': cookie(state, browser, 300) }, copy.lang);
      }
      if (url.pathname === '/oauth/continue' && request.method === 'GET') {
        const state = url.searchParams.get('state');
        if (!validProof(state)) throw new Error('state');
        const browser = (request.headers.get('Cookie') || '').split(';').map(v => v.trim()).find(v => v.startsWith(`${cookieName(state)}=`))?.split('=')[1];
        if (!validProof(browser)) throw new Error('cookie');
        const pending = await call(env, state, 'oauth_pending', { browserHash: await hash(browser) });
        const google = googleAuthorizationUrl(env, state, pending.nonce, pending.googleChallenge);
        return new Response(null, { status: 302, headers: { ...headers, Location: google.toString() } });
      }
      if (url.pathname === '/google/start' && request.method === 'GET') {
        const challenge = url.searchParams.get('challenge'), appState = url.searchParams.get('state');
        if (!validProof(challenge) || !validProof(appState)) return json({ error: 'invalid' }, 400);
        const destination = loginDestination(url, request.headers.get('User-Agent') || '');
        const state = random(), browser = random();
        const result = await call(env, state, 'init', { challenge, appState, browserHash: await hash(browser), ...destination });
        const google = googleAuthorizationUrl(env, state, result.nonce, result.googleChallenge);
        return new Response(null, { status: 302, headers: { ...headers, Location: google.toString(), 'Set-Cookie': cookie(state, browser, 300) } });
      }
      if (url.pathname === '/google/callback' && request.method === 'GET') {
        const state = url.searchParams.get('state');
        if (!validProof(state)) throw new Error('state');
        const browser = (request.headers.get('Cookie') || '').split(';').map(v => v.trim()).find(v => v.startsWith(`${cookieName(state)}=`))?.split('=')[1];
        if (!validProof(browser)) throw new Error('cookie');
        const result = await call(env, state, 'callback', { browserHash: await hash(browser), code: url.searchParams.get('code'), error: url.searchParams.get('error') });
        if (result.oauth) {
          const done = await completeMcpLogin(result, {
            issueCode: async (code, record) => call(env, `oauth_code_${await hash(code)}`, 'oauth_code_put', record),
            forget: () => call(env, state, 'oauth_forget', {}),
          });
          if (!done.redirect) throw new Error('oauth');
          return new Response(null, { status: 302, headers: { ...headers, Location: done.redirect, 'Set-Cookie': cookie(state, '', 0) } });
        }
        const destination = callbackDestination(result, state);
        const extra = { 'Set-Cookie': cookie(state, '', 0) };
        if (destination.platform === 'web') {
          return new Response(null, { status: 302, headers: { ...headers, ...extra, Location: destination.location } });
        }
        const link = destination.location.replaceAll('&', '&amp;');
        const label = destination.platform === 'ios' ? 'iOS' : 'Android';
        const copy = pageCopy(request);
        const statusText = result.ticket ? copy.confirmed : copy.incomplete;
        return html(`<p>${statusText}</p><p><a href="${link}">${copy.back} (${label})</a></p>`, 200, extra, copy.lang);
      }
      if (url.pathname === '/exchange' && request.method === 'POST') {
        const input = await boundedJson(request);
        if (!validProof(input.attempt)) throw new Error('attempt');
        const user = await call(env, input.attempt, 'consume', input);
        const syncToken = `cd.${random()}`;
        await call(env, `access_${await hash(syncToken)}`, 'access_create', { user });
        return json({ ...user, syncToken });
      }
      return json({ error: 'not_found' }, 404);
    } catch {
      const copy = pageCopy(request);
      return html(`<p>${copy.expired}</p>`, 400, {}, copy.lang);
    }
  },
};
