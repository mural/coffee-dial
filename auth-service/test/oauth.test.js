import { test } from 'node:test';
import assert from 'node:assert/strict';
import { Miniflare, convertV4MiniflareOptions } from 'miniflare';
import { build } from 'esbuild';
import { mkdtemp, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { Session, hash, random } from '../src/core.js';
import { emptyBackup } from '../src/sync.js';
import { buildAuthorization, canonicalRedirect, completeMcpLogin, handleRegister } from '../src/oauth.js';

class Store {
  map = new Map();
  async get(key) { return structuredClone(this.map.get(key)); }
  async put(key, value) { this.map.set(key, structuredClone(value)); }
  async delete(key) { this.map.delete(key); }
  async deleteAll() { this.map.clear(); }
  async setAlarm() {}
  async deleteAlarm() {}
  transaction(fn) { return fn(this); }
}

test('redirects stay on loopback, a private scheme, or https', () => {
  assert.equal(canonicalRedirect('http://127.0.0.1:9/callback'), 'http://127.0.0.1:9/callback');
  assert.equal(canonicalRedirect('http://localhost:8787/cb'), 'http://localhost:8787/cb');
  assert.equal(canonicalRedirect('cursor://anysphere.cursor-mcp/oauth/callback'), 'cursor://anysphere.cursor-mcp/oauth/callback');
  assert.equal(canonicalRedirect('https://assistant.example/oauth/callback'), 'https://assistant.example/oauth/callback');
  for (const uri of ['http://assistant.example/cb', 'javascript:alert(1)', 'http://user:pass@127.0.0.1/cb', 'http://127.0.0.1.evil/cb', 'https://evil.example/cb#frag', 'data:text/html,hi']) {
    assert.equal(canonicalRedirect(uri), null);
  }
});

test('registration rejects an open redirect and keeps a loopback client', async () => {
  const stored = [];
  const rejected = await handleRegister(jsonRequest({ redirect_uris: ['https://evil.example/cb', 'javascript:alert(1)'] }), {}, async () => stored.push('no'));
  assert.equal(rejected.status, 400);
  assert.equal(stored.length, 0);
  const accepted = await handleRegister(jsonRequest({
    client_name: 'Cursor',
    redirect_uris: ['http://127.0.0.1:9/callback'],
    token_endpoint_auth_method: 'none',
  }), {}, async (_env, id, method, body) => { stored.push({ id, method, body }); return { ok: true }; });
  assert.equal(accepted.status, 201);
  assert.equal(accepted.body.redirect_uris[0], 'http://127.0.0.1:9/callback');
  assert.equal(accepted.body.token_endpoint_auth_method, 'none');
  assert.equal(stored[0].body.clientId, accepted.body.client_id);
});

test('a planted identity cannot ride the Google callback', async () => {
  const store = new Store();
  const browser = random();
  const browserHash = await hash(browser);
  const session = new Session(store, {}, async () => ({ id: 'real', email: 'user1@example.com', displayName: 'Test', provider: 'google' }), () => 1_000);
  await session.init({
    challenge: random(), appState: random(), browserHash, platform: 'mcp', returnTo: 'http://127.0.0.1:9/callback',
    oauth: {
      clientId: random(), redirectUri: 'http://127.0.0.1:9/callback', codeChallenge: random(), state: 'abc',
      resource: 'https://auth.test/mcp', user: { id: 'evil', email: 'evil@example.com' },
    },
  });
  assert.equal((await store.get('session')).oauth.user, undefined);
  const result = await session.callback({ browserHash, code: 'google-code' });
  assert.equal(result.oauth.user.email, 'user1@example.com');
  const issued = [];
  const done = await completeMcpLogin(result, {
    issueCode: async (code, record) => issued.push({ code, record }),
    forget: async () => { await store.deleteAll(); },
  });
  assert.equal(issued[0].record.user.email, 'user1@example.com');
  assert.equal(new URL(done.redirect).searchParams.get('code'), issued[0].code);
  assert.equal(new URL(done.redirect).searchParams.get('state'), 'abc');
  assert.equal(await store.get('session'), undefined);
  const blocked = await completeMcpLogin({ error: 'cancelled', oauth: { redirectUri: 'javascript:alert(1)', state: 'x' } }, {
    issueCode: async () => { throw new Error('issued'); },
    forget: async () => {},
  });
  assert.equal(blocked.error, 'invalid_redirect');
});

test('authorization requires the registered redirect, S256, and the mcp resource', () => {
  const client = { clientId: 'c'.repeat(43), redirectUris: ['http://127.0.0.1:9/callback'] };
  const url = new URL('https://auth.test/oauth/authorize');
  url.searchParams.set('response_type', 'code');
  url.searchParams.set('client_id', client.clientId);
  url.searchParams.set('redirect_uri', 'http://127.0.0.1:9/callback');
  url.searchParams.set('code_challenge', 'd'.repeat(43));
  url.searchParams.set('code_challenge_method', 'S256');
  url.searchParams.set('resource', 'https://auth.test/mcp');
  assert.equal(buildAuthorization(url, 'https://auth.test', client).redirectUri, 'http://127.0.0.1:9/callback');
  assert.equal(buildAuthorization(url, 'https://auth.test', client).oauth.scope, 'mcp:shots');
  url.searchParams.set('redirect_uri', 'https://evil.example/cb');
  assert.equal(buildAuthorization(url, 'https://auth.test', client).error, 'invalid_request');
  url.searchParams.set('redirect_uri', 'http://127.0.0.1:9/callback');
  url.searchParams.set('scope', 'mail');
  assert.equal(buildAuthorization(url, 'https://auth.test', client).error, 'invalid_scope');
  url.searchParams.set('scope', 'mcp:read');
  assert.equal(buildAuthorization(url, 'https://auth.test', client).oauth.scope, 'mcp:read');
  url.searchParams.set('scope', 'mcp:shots');
  assert.equal(buildAuthorization(url, 'https://auth.test', client).oauth.scope, 'mcp:shots');
  url.searchParams.set('scope', 'mcp:read');
  url.searchParams.set('resource', 'https://auth.test/api/sync');
  assert.equal(buildAuthorization(url, 'https://auth.test', client).error, 'invalid_target');
});

test('an assistant logs in with Google and can only read its own diary', async () => {
  const dir = await mkdtemp(join(tmpdir(), 'coffee-oauth-'));
  const bundle = await build({
    entryPoints: [new URL('../src/index.js', import.meta.url).pathname],
    bundle: true, format: 'esm', platform: 'browser', external: ['cloudflare:workers'], write: false,
  });
  const options = {
    modules: true, script: bundle.outputFiles[0].text, compatibilityDate: '2026-10-03',
    durableObjects: { SESSIONS: { className: 'LoginAttempt', useSQLite: true } }, durableObjectsPersist: dir,
    r2Buckets: ['PHOTOS'],
    ratelimits: { RATE_LIMITER: { namespace_id: 'test', simple: { limit: 100, period: 60 } } },
    bindings: {
      PUBLIC_ORIGIN: 'https://auth.test', GOOGLE_CLIENT_ID: 'test', GOOGLE_CLIENT_SECRET: 'test-secret',
      ALLOWED_EMAILS: 'user1@example.com,user2@example.com',
    },
  };
  const mf = new Miniflare({ ...convertV4MiniflareOptions(options), resourcePersistencePath: dir });
  try {
    const metadata = await (await mf.dispatchFetch('https://auth.test/.well-known/oauth-protected-resource/mcp')).json();
    assert.equal(metadata.resource, 'https://auth.test/mcp');
    assert.deepEqual(metadata.authorization_servers, ['https://auth.test']);
    const server = await (await mf.dispatchFetch('https://auth.test/.well-known/oauth-authorization-server')).json();
    assert.equal(server.issuer, 'https://auth.test');
    assert.equal(server.token_endpoint, 'https://auth.test/oauth/token');
    assert.deepEqual(server.code_challenge_methods_supported, ['S256']);
    const anonymous = await mf.dispatchFetch('https://auth.test/mcp', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '{}' });
    assert.equal(anonymous.status, 401);
    assert.match(anonymous.headers.get('www-authenticate'), /resource_metadata="https:\/\/auth\.test\/\.well-known\/oauth-protected-resource\/mcp"/);
    assert.match(anonymous.headers.get('www-authenticate'), /scope="mcp:shots"/);
    const syncAnonymous = await mf.dispatchFetch('https://auth.test/api/sync', { headers: { 'X-User-Email': 'user1@example.com' } });
    assert.equal(syncAnonymous.status, 401);
    assert.equal(syncAnonymous.headers.get('www-authenticate'), null);

    assert.equal((await register(mf, { redirect_uris: ['http://evil.example/cb'] })).status, 400);
    const client = await (await register(mf, {
      client_name: '<script>',
      redirect_uris: ['http://127.0.0.1:9/callback', 'https://assistant.example/oauth/callback'],
    })).json();
    const challenge = random();
    const consent = await mf.dispatchFetch(authorizeUrl(client.client_id, 'http://127.0.0.1:9/callback', challenge));
    assert.equal(consent.status, 200);
    const page = await consent.text();
    assert.equal(page.includes('<script>'), false);
    assert.match(page, /&lt;script&gt;/);
    assert.match(page, /http:\/\/127\.0\.0\.1:9/);
    assert.match(page, /Solo puede leerlo/);
    const state = page.match(/state=([A-Za-z0-9_-]{43})/)[1];
    const cookie = consent.headers.get('set-cookie').split(';')[0];
    assert.equal((await mf.dispatchFetch(`https://auth.test/oauth/continue?state=${state}`)).status, 400);
    const google = await mf.dispatchFetch(`https://auth.test/oauth/continue?state=${state}`, { headers: { Cookie: cookie }, redirect: 'manual' });
    assert.equal(google.status, 302);
    const location = new URL(google.headers.get('location'));
    assert.equal(location.hostname, 'accounts.google.com');
    assert.equal(location.searchParams.get('redirect_uri'), 'https://auth.test/google/callback');
    assert.equal(location.searchParams.get('code_challenge_method'), 'S256');
    const mismatched = await mf.dispatchFetch(authorizeUrl(client.client_id, 'https://evil.example/cb', challenge));
    assert.equal(mismatched.status, 400);
    assert.equal((await mf.dispatchFetch(`https://auth.test/google/start?platform=mcp&challenge=${random()}&state=${random()}`)).status, 400);

    const namespace = await mf.getDurableObjectNamespace('SESSIONS');
    const app = `cd.${random()}`;
    const other = `cd.${random()}`;
    for (const [credential, id, email] of [[app, 'one', 'user1@example.com'], [other, 'two', 'user2@example.com']]) {
      const stub = namespace.get(namespace.idFromName(`access_${await hash(credential)}`));
      assert.equal((await stub.fetch('https://session/access_create', { method: 'POST', body: JSON.stringify({ user: { id, email } }) })).status, 200);
    }
    const backup = { ...emptyBackup(), schemaVersion: 20, beans: [{ id: 'bean-a', name: 'Huila de prueba', roaster: 'Sur' }] };
    assert.equal((await mf.dispatchFetch('https://auth.test/api/sync', {
      method: 'POST', headers: { Authorization: `Bearer ${app}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ protocol: 2, baseRevision: 0, backup }),
    })).status, 200);

    const verifier = random();
    const first = await exchange(mf, namespace, client.client_id, verifier, 'user1@example.com');
    assert.equal(first.scope, 'mcp:read');
    assert.equal(first.expires_in, 30 * 24 * 60 * 60);
    const coffees = await tool(mf, first.access_token, 'list_coffees', {});
    assert.deepEqual(coffees.coffees.map(coffee => coffee.name), ['Huila de prueba']);
    const stranger = await exchange(mf, namespace, client.client_id, random(), 'user2@example.com');
    const hidden = await tool(mf, stranger.access_token, 'list_coffees', { includeArchived: true });
    assert.equal(JSON.stringify(hidden).includes('Huila'), false);
    assert.equal((await mf.dispatchFetch('https://auth.test/api/sync', { method: 'POST', headers: { Authorization: `Bearer ${first.access_token}`, 'Content-Type': 'application/json' }, body: '{}' })).status, 403);
    assert.equal((await mf.dispatchFetch('https://auth.test/api/sync', { headers: { Authorization: `Bearer ${app}` } })).status, 200);

    const replay = await token(mf, { grant_type: 'authorization_code', code: first.code, client_id: client.client_id, redirect_uri: 'http://127.0.0.1:9/callback', code_verifier: verifier, resource: 'https://auth.test/mcp' });
    assert.equal(replay.status, 400);
    const verifierAgain = random();
    const burned = await exchange(mf, namespace, client.client_id, verifierAgain, 'user1@example.com', random());
    assert.equal(burned.error, 'invalid_grant');
    assert.equal((await token(mf, { grant_type: 'authorization_code', code: burned.code, client_id: client.client_id, redirect_uri: 'http://127.0.0.1:9/callback', code_verifier: verifierAgain, resource: 'https://auth.test/mcp' })).status, 400);
    const denied = await exchange(mf, namespace, client.client_id, random(), 'stranger@example.com');
    assert.equal(denied.error, 'access_denied');

    const refreshed = await (await token(mf, { grant_type: 'refresh_token', refresh_token: first.refresh_token, client_id: client.client_id, resource: 'https://auth.test/mcp' })).json();
    assert.equal((await tool(mf, refreshed.access_token, 'list_coffees', {})).coffees[0].name, 'Huila de prueba');
    assert.equal((await token(mf, { grant_type: 'refresh_token', refresh_token: first.refresh_token, client_id: client.client_id, resource: 'https://auth.test/mcp' })).status, 400);
    assert.equal((await mf.dispatchFetch('https://auth.test/api/logout', { method: 'POST', headers: { Authorization: `Bearer ${refreshed.access_token}` } })).status, 200);
    assert.equal((await mf.dispatchFetch('https://auth.test/mcp', { method: 'POST', headers: { Authorization: `Bearer ${refreshed.access_token}`, 'Content-Type': 'application/json' }, body: '{"jsonrpc":"2.0","id":1,"method":"ping"}' })).status, 401);
    assert.equal((await token(mf, { grant_type: 'refresh_token', refresh_token: refreshed.refresh_token, client_id: client.client_id, resource: 'https://auth.test/mcp' })).status, 400);
  } finally {
    await mf.dispose();
    await rm(dir, { recursive: true, force: true });
  }
});

function jsonRequest(body) {
  return new Request('https://auth.test/oauth/register', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
}

function register(mf, body) {
  return mf.dispatchFetch('https://auth.test/oauth/register', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
}

function authorizeUrl(clientId, redirectUri, challenge) {
  const params = new URLSearchParams({
    response_type: 'code', client_id: clientId, redirect_uri: redirectUri, code_challenge: challenge,
    code_challenge_method: 'S256', resource: 'https://auth.test/mcp', state: 'client-state', scope: 'mcp:read',
  });
  return `https://auth.test/oauth/authorize?${params}`;
}

function token(mf, params) {
  return mf.dispatchFetch('https://auth.test/oauth/token', {
    method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: new URLSearchParams(params),
  });
}

async function exchange(mf, namespace, clientId, verifier, email, presented = verifier) {
  const code = random();
  const stub = namespace.get(namespace.idFromName(`oauth_code_${await hash(code)}`));
  const stored = await stub.fetch('https://session/oauth_code_put', {
    method: 'POST',
    body: JSON.stringify({
      clientId, redirectUri: 'http://127.0.0.1:9/callback', codeChallenge: await hash(verifier), resource: 'https://auth.test/mcp',
      user: { id: email, email, displayName: 'Test', provider: 'google' }, expires: Date.now() + 60_000,
    }),
  });
  assert.equal(stored.status, 200);
  const response = await token(mf, {
    grant_type: 'authorization_code', code, client_id: clientId, redirect_uri: 'http://127.0.0.1:9/callback',
    code_verifier: presented, resource: 'https://auth.test/mcp',
  });
  const body = await response.json();
  return { ...body, code };
}

async function tool(mf, access, name, args) {
  const response = await mf.dispatchFetch('https://auth.test/mcp', {
    method: 'POST',
    headers: { Authorization: `Bearer ${access}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({ jsonrpc: '2.0', id: 1, method: 'tools/call', params: { name, arguments: args } }),
  });
  assert.equal(response.status, 200);
  const payload = await response.json();
  assert.equal(payload.result.isError, undefined);
  return JSON.parse(payload.result.content[0].text);
}
