import { test } from 'node:test';
import assert from 'node:assert/strict';
import { Miniflare, convertV4MiniflareOptions } from 'miniflare';
import { build } from 'esbuild';
import { mkdtemp, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { random, hash } from '../src/core.js';
import { emptyBackup } from '../src/sync.js';
import { handleMcp } from '../src/mcp.js';
import { brewHistory, findRecipes, listCoffees, parseSyncDocument } from '../../mcp/src/backup.js';

const respond = {
  json: (body, status = 200) => ({ status, body }),
  accepted: () => ({ status: 202, body: null }),
};

function messageRequest(body) {
  return new Request('https://auth.test/mcp', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
}

test('tools/call reads one document and drops photo bytes', async () => {
  const document = {
    protocol: 2,
    revision: 4,
    backup: {
      format: 'coffee-dial-backup',
      schemaVersion: 20,
      exportedAt: '2026-01-01T00:00:00.000Z',
      beans: [{ id: 'b', name: 'Huila', roaster: 'Sur', photo: { id: '11111111-1111-4111-8111-111111111111', jpeg: 'SECRETJPEG' } }],
      shots: [],
      recipes: [],
    },
  };
  const response = await handleMcp(
    messageRequest({ jsonrpc: '2.0', id: 1, method: 'tools/call', params: { name: 'list_coffees', arguments: {} } }),
    async () => document,
    respond,
  );
  assert.equal(response.status, 200);
  const text = response.body.result.content[0].text;
  assert.equal(text.includes('SECRETJPEG'), false);
  const parsed = JSON.parse(text);
  assert.equal(parsed.source, 'coffee-dial-sync');
  assert.equal(parsed.revision, 4);
  assert.equal(parsed.coffees[0].name, 'Huila');
  const bad = await handleMcp(
    messageRequest({ jsonrpc: '2.0', id: 2, method: 'tools/call', params: { name: 'get_brew_history', arguments: { limit: 0 } } }),
    async () => document,
    respond,
  );
  assert.equal(bad.body.result.isError, true);
  assert.match(bad.body.result.content[0].text, /límite/);
});

test('POST /mcp authorizes the session and reads only that account', async () => {
  const dir = await mkdtemp(join(tmpdir(), 'coffee-mcp-'));
  const bundle = await build({
    entryPoints: [new URL('../src/index.js', import.meta.url).pathname],
    bundle: true,
    format: 'esm',
    platform: 'browser',
    external: ['cloudflare:workers'],
    write: false,
  });
  assert.equal(bundle.outputFiles[0].text.includes('node:fs'), false);
  assert.equal(bundle.outputFiles[0].text.includes('readFileSync'), false);
  const options = {
    modules: true,
    script: bundle.outputFiles[0].text,
    compatibilityDate: '2026-10-03',
    durableObjects: { SESSIONS: { className: 'LoginAttempt', useSQLite: true } },
    durableObjectsPersist: dir,
    r2Buckets: ['PHOTOS'],
    ratelimits: { RATE_LIMITER: { namespace_id: 'test', simple: { limit: 100, period: 60 } } },
    bindings: {
      PUBLIC_ORIGIN: 'https://auth.test',
      GOOGLE_CLIENT_ID: 'test',
      ALLOWED_EMAILS: 'user1@example.com,user2@example.com',
    },
  };
  const mf = new Miniflare({ ...convertV4MiniflareOptions(options), resourcePersistencePath: dir });
  try {
    const namespace = await mf.getDurableObjectNamespace('SESSIONS');
    const token = `cd.${random()}`;
    const other = `cd.${random()}`;
    for (const [credential, id, email] of [[token, 'one', 'user1@example.com'], [other, 'two', 'user2@example.com']]) {
      const stub = namespace.get(namespace.idFromName(`access_${await hash(credential)}`));
      const created = await stub.fetch('https://session/access_create', {
        method: 'POST',
        body: JSON.stringify({ user: { id, email } }),
      });
      assert.equal(created.status, 200);
    }
    const mcp = (credential, body, method = 'POST') => mf.dispatchFetch('https://auth.test/mcp', {
      method,
      headers: {
        ...(credential ? { Authorization: `Bearer ${credential}` } : {}),
        'Content-Type': 'application/json',
        'X-User-Email': 'user1@example.com',
      },
      ...(body ? { body: JSON.stringify(body) } : {}),
    });
    const rpc = (credential, method, params, id = 1) => mcp(credential, { jsonrpc: '2.0', id, method, params });
    const tool = async (credential, name, args) => {
      const response = await rpc(credential, 'tools/call', { name, arguments: args });
      assert.equal(response.status, 200);
      const payload = await response.json();
      assert.equal(payload.result.isError, undefined);
      return JSON.parse(payload.result.content[0].text);
    };

    assert.equal((await mcp(null, { jsonrpc: '2.0', id: 1, method: 'initialize' })).status, 401);
    assert.equal((await mf.dispatchFetch('https://auth.test/mcp?email=user1@example.com', {
      method: 'POST',
      headers: { 'X-User-Email': 'user1@example.com', 'Content-Type': 'application/json' },
      body: JSON.stringify({ jsonrpc: '2.0', id: 1, method: 'tools/list' }),
    })).status, 401);

    const legacy = {
      ...emptyBackup(),
      schemaVersion: 20,
      beans: [{ id: 'legacy', name: 'Legado que no debe copiarse', roaster: '' }],
    };
    const legacyStub = namespace.get(namespace.idFromName('sync_v2_google_one'));
    assert.equal((await legacyStub.fetch('https://session/sync_seed', {
      method: 'POST',
      body: JSON.stringify({ backup: legacy }),
    })).status, 200);
    const before = await tool(token, 'list_coffees', {});
    assert.deepEqual(before.coffees, []);
    const account = namespace.get(namespace.idFromName(`sync_v2_email_${await hash('user1@example.com')}`));
    assert.equal((await (await account.fetch('https://session/sync_read', { method: 'POST', body: '{}' })).json()).revision, 0);

    const shotAt = Date.parse('2026-12-01T15:00:00.000Z');
    const first = {
      ...emptyBackup(),
      schemaVersion: 20,
      beans: [
        { id: 'bean-a', name: 'Huila de prueba', roaster: 'Sur', origin: 'Colombia' },
        { id: 'bean-arch', name: 'Archivado de a', roaster: '', archived: true },
      ],
      shots: [{
        id: 'shot-a', beanId: 'bean-a', createdAt: shotAt, dose: 18, output: 36, seconds: 28,
        grind: '12', notes: 'notas privadas de a', rating: 4, tags: ['Andrea'],
      }],
      recipes: [{
        id: 'recipe-a', name: 'Huila de mañana', beanName: 'Huila de prueba', roaster: 'Sur',
        dose: 18, output: 36, grind: '12',
      }],
    };
    const second = {
      ...emptyBackup(),
      schemaVersion: 20,
      beans: [{ id: 'bean-b', name: 'Solo de b', roaster: 'Norte' }],
    };
    const upload = (credential, backup) => mf.dispatchFetch('https://auth.test/api/sync', {
      method: 'POST',
      headers: { Authorization: `Bearer ${credential}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ protocol: 2, baseRevision: 0, backup }),
    });
    assert.equal((await upload(token, first)).status, 200);
    assert.equal((await upload(other, second)).status, 200);

    const listed = await (await rpc(token, 'tools/list')).json();
    assert.deepEqual(listed.result.tools.map(item => item.name), ['list_coffees', 'get_brew_history', 'get_recipe']);
    assert.equal(listed.result.tools.every(item => item.annotations.readOnlyHint === true), true);

    const stored = await (await mf.dispatchFetch('https://auth.test/api/sync', {
      headers: { Authorization: `Bearer ${token}` },
    })).json();
    const diary = parseSyncDocument(JSON.stringify(stored));
    assert.deepEqual(await tool(token, 'list_coffees', {}), listCoffees(diary, {}));
    assert.deepEqual(await tool(token, 'list_coffees', { includeArchived: true }), listCoffees(diary, { includeArchived: true }));
    const history = await tool(token, 'get_brew_history', { coffee: 'Huila', limit: 5 });
    assert.deepEqual(history, brewHistory(diary, { coffee: 'Huila', limit: 5 }));
    assert.equal(history.shots[0].notes, 'notas privadas de a');
    assert.deepEqual(history.shots[0].tags, ['Andrea']);
    const recipes = await tool(token, 'get_recipe', { query: 'mañana' });
    assert.deepEqual(recipes, findRecipes(diary, { query: 'mañana' }));
    assert.equal(recipes.recipes[0].name, 'Huila de mañana');

    const otherCoffees = await tool(other, 'list_coffees', { includeArchived: true });
    assert.deepEqual(otherCoffees.coffees.map(coffee => coffee.name), ['Solo de b']);
    assert.equal(JSON.stringify(otherCoffees).includes('Huila'), false);
    assert.equal(JSON.stringify(otherCoffees).includes('notas privadas'), false);
    assert.deepEqual((await tool(other, 'get_recipe', { query: 'Huila' })).recipes, []);
    assert.equal((await (await account.fetch('https://session/sync_read', { method: 'POST', body: '{}' })).json()).revision, stored.revision);

    const reader = `cd.${random()}`;
    const writer = `cd.${random()}`;
    for (const [credential, scope] of [[reader, 'mcp:read'], [writer, 'mcp:recipes']]) {
      const stub = namespace.get(namespace.idFromName(`access_${await hash(credential)}`));
      assert.equal((await stub.fetch('https://session/access_create', {
        method: 'POST', body: JSON.stringify({ user: { id: 'one', email: 'user1@example.com' }, scope }),
      })).status, 200);
    }
    const readTools = await (await rpc(reader, 'tools/list')).json();
    assert.equal(readTools.result.tools.some(item => item.name === 'save_recipe'), false);
    const denied = await (await rpc(reader, 'tools/call', {
      name: 'save_recipe', arguments: { name: 'No', coffee: 'Huila de prueba', dose: 18, output: 36, grind: '12' },
    })).json();
    assert.equal(denied.result.isError, true);
    assert.match(denied.result.content[0].text, /solo puede leer/);
    assert.equal((await (await account.fetch('https://session/sync_read', { method: 'POST', body: '{}' })).json()).revision, stored.revision);
    const writeTools = await (await rpc(writer, 'tools/list')).json();
    assert.equal(writeTools.result.tools.find(item => item.name === 'save_recipe').annotations.readOnlyHint, false);
    assert.equal(writeTools.result.tools.some(item => item.name === 'save_shot'), false);
    const saved = await tool(writer, 'save_recipe', {
      name: 'Huila de tarde', coffee: 'Huila de prueba', roaster: 'Sur', dose: 18, output: 40, grind: '11', milkFoam: 'LOW',
    });
    assert.equal(saved.saved, true);
    assert.equal(saved.recipe.milkFoam, 'LOW');
    assert.equal(saved.recipe.notes, undefined);
    const kept = await tool(writer, 'get_recipe', { query: 'Huila' });
    assert.deepEqual(kept.recipes.map(recipe => recipe.name).sort(), ['Huila de mañana', 'Huila de tarde']);
    assert.equal((await tool(writer, 'get_brew_history', { coffee: 'Huila', limit: 5 })).shots[0].notes, 'notas privadas de a');
    const renamed = await tool(writer, 'save_recipe', {
      id: saved.recipe.id, name: 'Huila de noche', coffee: 'Huila de prueba', roaster: 'Sur', dose: 18, output: 36, grind: '12',
    });
    assert.equal(renamed.recipe.id, saved.recipe.id);
    assert.equal(renamed.recipe.name, 'Huila de noche');
    const invalid = await (await rpc(writer, 'tools/call', {
      name: 'save_recipe', arguments: { name: 'Rota', coffee: 'Huila de prueba', dose: 0, output: 36, grind: '12' },
    })).json();
    assert.equal(invalid.result.isError, true);
    assert.equal((await tool(other, 'get_recipe', { query: 'noche' })).recipes.length, 0);

    const beforeShot = (await (await account.fetch('https://session/sync_read', { method: 'POST', body: '{}' })).json()).revision;
    const deniedShot = await (await rpc(writer, 'tools/call', {
      name: 'save_shot', arguments: { coffee: 'Huila de prueba', dose: 18, output: 36, seconds: 25, grind: '12' },
    })).json();
    assert.equal(deniedShot.result.isError, true);
    assert.match(deniedShot.result.content[0].text, /no puede guardar extracciones/);
    assert.equal((await (await account.fetch('https://session/sync_read', { method: 'POST', body: '{}' })).json()).revision, beforeShot);
    const brewer = `cd.${random()}`;
    const brewerStub = namespace.get(namespace.idFromName(`access_${await hash(brewer)}`));
    assert.equal((await brewerStub.fetch('https://session/access_create', {
      method: 'POST', body: JSON.stringify({ user: { id: 'one', email: 'user1@example.com' }, scope: 'mcp:shots' }),
    })).status, 200);
    const brewTools = await (await rpc(brewer, 'tools/list')).json();
    assert.deepEqual(brewTools.result.tools.map(item => item.name), ['list_coffees', 'get_brew_history', 'get_recipe', 'save_recipe', 'save_shot']);
    const shot = await tool(brewer, 'save_shot', {
      coffee: 'Huila de prueba', dose: 18, output: 40, seconds: 27, grind: '11', rating: 5,
      notes: 'desde el asistente', tags: ['tarde', 'Tarde'], milkFoam: 'LOW',
    });
    assert.equal(shot.saved, true);
    assert.equal(shot.shot.coffee.name, 'Huila de prueba');
    assert.equal(shot.shot.rating, 5);
    assert.deepEqual(shot.shot.tags, ['tarde']);
    assert.equal(shot.shot.milkFoam, 'LOW');
    const savedHistory = await tool(brewer, 'get_brew_history', { coffee: 'Huila', limit: 5 });
    assert.equal(savedHistory.shots.length, 2);
    assert.equal(savedHistory.shots.find(item => item.id === 'shot-a').notes, 'notas privadas de a');
    const edited = await tool(brewer, 'save_shot', { id: shot.shot.id, rating: 4 });
    assert.equal(edited.shot.rating, 4);
    assert.equal(edited.shot.notes, 'desde el asistente');
    assert.deepEqual(edited.shot.tags, ['tarde']);
    assert.equal(edited.shot.milkFoam, 'LOW');
    const afterEdit = (await (await account.fetch('https://session/sync_read', { method: 'POST', body: '{}' })).json()).revision;
    const badShot = await (await rpc(brewer, 'tools/call', {
      name: 'save_shot', arguments: { coffee: 'Huila de prueba', dose: 0, output: 36, seconds: 25, grind: '12' },
    })).json();
    assert.equal(badShot.result.isError, true);
    const missingCoffee = await (await rpc(brewer, 'tools/call', {
      name: 'save_shot', arguments: { coffee: 'No está', dose: 18, output: 36, seconds: 25, grind: '12' },
    })).json();
    assert.equal(missingCoffee.result.isError, true);
    assert.match(missingCoffee.result.content[0].text, /No encontré ese café/);
    assert.equal((await (await account.fetch('https://session/sync_read', { method: 'POST', body: '{}' })).json()).revision, afterEdit);
    assert.equal(JSON.stringify(await tool(other, 'get_brew_history', { limit: 5 })).includes('desde el asistente'), false);
    assert.deepEqual((await tool(brewer, 'list_coffees', { includeArchived: true })).coffees.map(coffee => coffee.name).sort(), ['Archivado de a', 'Huila de prueba']);

    const rejected = await (await rpc(token, 'tools/call', { name: 'get_brew_history', arguments: { limit: 99 } })).json();
    assert.equal(rejected.result.isError, true);
    const missing = await rpc(token, 'resources/list');
    assert.equal((await missing.json()).error.code, -32601);
    const started = await (await rpc(token, 'initialize', { protocolVersion: '2025-06-18' })).json();
    assert.equal(started.result.protocolVersion, '2025-06-18');
    assert.equal(started.result.serverInfo.name, 'coffee-dial');
    const notice = await mcp(token, { jsonrpc: '2.0', method: 'notifications/initialized' });
    assert.equal(notice.status, 202);
    assert.equal(await notice.text(), '');
    assert.equal((await mcp(token, null, 'GET')).status, 405);
  } finally {
    await mf.dispose();
    await rm(dir, { recursive: true, force: true });
  }
});
