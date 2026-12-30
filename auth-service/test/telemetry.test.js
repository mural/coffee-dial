import { test } from 'node:test';
import assert from 'node:assert/strict';
import { Miniflare, convertV4MiniflareOptions } from 'miniflare';
import { build } from 'esbuild';
import { mkdtemp, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { random, hash } from '../src/core.js';
import { parseEvent, parseConfigPatch } from '../src/telemetry.js';

test('event and config parsers reject extra fields and unknown names', () => {
  assert.deepEqual(parseEvent({ name: 'app_open' }), { name: 'app_open', variant: null });
  assert.deepEqual(parseEvent({ name: 'shot_saved' }), { name: 'shot_saved', variant: null });
  assert.deepEqual(parseEvent({ name: 'home_viewed' }), { name: 'home_viewed', variant: null });
  assert.deepEqual(parseEvent({ name: 'track_viewed', variant: 'A' }), { name: 'track_viewed', variant: 'A' });
  assert.equal(parseEvent({ name: 'app_open', email: 'a@example.com' }), null);
  assert.equal(parseEvent({ name: 'app_open', notes: 'Private note' }), null);
  assert.equal(parseEvent({ name: 'app_open', variant: 'A', email: 'a@example.com' }), null);
  assert.equal(parseEvent({ name: 'app_open', variant: 'split' }), null);
  assert.equal(parseEvent({ name: 'login' }), null);
  assert.equal(parseEvent(['app_open']), null);
  assert.deepEqual(parseConfigPatch({ homeBeanPhoto: true }), { homeBeanPhoto: true });
  assert.deepEqual(parseConfigPatch({ usageVariant: 'B' }), { usageVariant: 'B' });
  assert.deepEqual(parseConfigPatch({ usageVariant: null }), { usageVariant: null });
  assert.equal(parseConfigPatch({ homeBeanPhoto: true, email: 'a@example.com' }), null);
  assert.equal(parseConfigPatch({ homeBeanPhoto: 'true' }), null);
  assert.equal(parseConfigPatch({ usageVariant: 'D' }), null);
});

test('first-party events and remote home photo flag', async () => {
  const dir = await mkdtemp(join(tmpdir(), 'coffee-telemetry-'));
  const bundle = await build({ entryPoints: [new URL('../src/index.js', import.meta.url).pathname], bundle: true, format: 'esm', platform: 'browser', external: ['cloudflare:workers'], write: false });
  const options = {
    modules: true, script: bundle.outputFiles[0].text, compatibilityDate: '2026-10-03',
    durableObjects: { SESSIONS: { className: 'LoginAttempt', useSQLite: true }, ADMIN_DIRECTORY: { className: 'AdminDirectory', useSQLite: true } },
    durableObjectsPersist: dir, ratelimits: { RATE_LIMITER: { namespace_id: 'test', simple: { limit: 100, period: 60 } } },
    bindings: { PUBLIC_ORIGIN: 'https://auth.test', GOOGLE_CLIENT_ID: 'test', ADMIN_GOOGLE_EMAIL: 'master@example.com', ALLOWED_EMAILS: 'master@example.com,other@example.com' }
  };
  let mf = new Miniflare({ ...convertV4MiniflareOptions(options), resourcePersistencePath: dir });
  try {
    const master = `cd.${random()}`, other = `cd.${random()}`;
    const ns = await mf.getDurableObjectNamespace('SESSIONS');
    for (const [token, id, email] of [[master, 'master-id', 'master@example.com'], [other, 'other-id', 'other@example.com']]) {
      const stub = ns.get(ns.idFromName(`access_${await hash(token)}`));
      assert.equal((await stub.fetch('https://session/access_create', { method: 'POST', body: JSON.stringify({ user: { id, email } }) })).status, 200);
    }
    const request = (path, { token, method = 'GET', body } = {}) => mf.dispatchFetch(`https://auth.test${path}`, {
      method, headers: { ...(token ? { Authorization: `Bearer ${token}` } : {}), 'Content-Type': 'application/json' },
      ...(body ? { body: JSON.stringify(body) } : {})
    });

    assert.deepEqual(await (await request('/api/config')).json(), { homeBeanPhoto: false, usageVariant: null });
    assert.equal((await request('/api/config', { method: 'POST', body: { homeBeanPhoto: true } })).status, 405);
    assert.equal((await request('/api/events', { method: 'POST', body: { name: 'app_open' } })).status, 200);
    assert.equal((await request('/api/events', { method: 'POST', body: { name: 'home_viewed' } })).status, 200);
    assert.equal((await request('/api/events', { method: 'POST', body: { name: 'shot_saved' } })).status, 200);
    assert.equal((await request('/api/events', { method: 'POST', body: { name: 'track_viewed', variant: 'A' } })).status, 200);
    assert.equal((await request('/api/events', { method: 'POST', body: { name: 'shot_started', variant: 'B' } })).status, 200);
    assert.equal((await request('/api/events', { method: 'POST', body: { name: 'app_open', email: 'other@example.com' } })).status, 400);
    assert.equal((await request('/api/events', { method: 'POST', body: { name: 'shot_saved', notes: 'Private note' } })).status, 400);
    assert.equal((await request('/api/events', { method: 'POST', body: { name: 'home_viewed', variant: 'A', notes: 'Private note' } })).status, 400);
    assert.equal((await request('/api/events')).status, 405);

    assert.equal((await request('/api/admin/analytics')).status, 401);
    assert.equal((await request('/api/admin/analytics', { token: other })).status, 403);
    assert.equal((await request('/api/admin/config', { token: other, method: 'POST', body: { homeBeanPhoto: true } })).status, 403);
    const analytics = await (await request('/api/admin/analytics', { token: master })).json();
    assert.deepEqual(analytics.totals.map(row => [row.name, row.count]).sort(), [['app_open', 1], ['home_viewed', 1], ['shot_saved', 1], ['shot_started', 1], ['track_viewed', 1]]);
    const today = new Date().toISOString().slice(0, 10);
    assert.equal(analytics.daily.some(row => row.name === 'track_viewed' && row.day === today && row.variant === 'A' && row.count === 1), true);
    assert.equal(analytics.daily.some(row => row.name === 'app_open' && row.day === today && row.variant === '' && row.count === 1), true);
    assert.equal(JSON.stringify(analytics).includes('example.com'), false);
    assert.equal(JSON.stringify(analytics).includes('Private note'), false);

    assert.deepEqual(await (await request('/api/admin/config', { token: master })).json(), { homeBeanPhoto: false, usageVariant: null });
    assert.deepEqual(await (await request('/api/admin/config', { token: master, method: 'POST', body: { homeBeanPhoto: true } })).json(), { homeBeanPhoto: true, usageVariant: null });
    assert.deepEqual(await (await request('/api/config')).json(), { homeBeanPhoto: true, usageVariant: null });
    assert.deepEqual(await (await request('/api/admin/config', { token: master, method: 'POST', body: { usageVariant: 'split' } })).json(), { homeBeanPhoto: true, usageVariant: 'split' });
    assert.deepEqual(await (await request('/api/config')).json(), { homeBeanPhoto: true, usageVariant: 'split' });
    await mf.dispose();
    mf = new Miniflare({ ...convertV4MiniflareOptions(options), resourcePersistencePath: dir });
    assert.deepEqual(await (await request('/api/config')).json(), { homeBeanPhoto: true, usageVariant: 'split' });
    assert.deepEqual(await (await request('/api/admin/config', { token: master, method: 'POST', body: { homeBeanPhoto: false } })).json(), { homeBeanPhoto: false, usageVariant: 'split' });
    assert.deepEqual(await (await request('/api/admin/config', { token: master, method: 'POST', body: { usageVariant: null } })).json(), { homeBeanPhoto: false, usageVariant: null });
    assert.deepEqual(await (await request('/api/config')).json(), { homeBeanPhoto: false, usageVariant: null });
  } finally { await mf.dispose(); await rm(dir, { recursive: true, force: true }); }
});
