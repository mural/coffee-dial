import { test } from 'node:test';
import assert from 'node:assert/strict';
import { commitShot } from '../src/shot.js';
import { validateBackup } from '../src/sync.js';

const created = { coffee: 'Huila', dose: 18, output: 40, seconds: 27, grind: '11', rating: 5, notes: 'nueva', tags: ['tarde', 'Tarde'], milkFoam: 'LOW', machine: 'la marzocco' };

test('a new shot keeps the other records and retries when another edit landed first', async () => {
  const document = diary();
  let writes = 0;
  const saved = await commitShot(async () => structuredClone(document), async (backup) => {
    writes += 1;
    validateBackup(backup);
    if (writes === 1) {
      document.revision = 2;
      document.backup.beans.push({ id: 'bean-new', name: 'Otro', roaster: '' });
      return { conflict: true };
    }
    document.revision = 3;
    document.backup = backup;
    return document;
  }, created);
  assert.equal(saved.revision, 3);
  assert.equal(saved.shot.coffee.name, 'Huila');
  assert.deepEqual(saved.shot.tags, ['tarde']);
  assert.equal(saved.shot.machineId, 'machine-1');
  assert.equal(document.backup.beans.map(bean => bean.name).join(','), 'Huila,Otro');
  assert.equal(document.backup.shots[0].notes, 'queda');
  assert.equal(document.backup.shots[1].machine, 'La Marzocco');
  assert.equal(document.backup.machines.length, 1);
  assert.equal(document.backup.recipes[0].name, 'Mañana');
});

test('a changed shot is returned instead of overwritten', async () => {
  const document = diary();
  let writes = 0;
  const outcome = await commitShot(async () => structuredClone(document), async () => {
    writes += 1;
    document.revision = 2;
    document.backup.shots[0] = { ...document.backup.shots[0], rating: 2 };
    return { conflict: true };
  }, { id: 'shot-a', rating: 5 });
  assert.equal(writes, 1);
  assert.equal(outcome.conflict, true);
  assert.equal(outcome.current.rating, 2);
  assert.equal(outcome.attempted.rating, 5);
  assert.equal(document.backup.shots[0].rating, 2);
});

test('an edit keeps omitted notes and skips a write when nothing changed', async () => {
  const document = diary();
  let writes = 0;
  const saved = await commitShot(async () => structuredClone(document), async (backup) => {
    writes += 1;
    validateBackup(backup);
    document.backup = backup;
    document.revision = 2;
    return document;
  }, { id: 'shot-a', rating: 5 });
  assert.equal(saved.shot.notes, 'queda');
  assert.deepEqual(saved.shot.tags, ['Andrea']);
  assert.equal(saved.shot.rating, 5);
  const same = await commitShot(async () => structuredClone(document), async () => { writes += 1; throw new Error('wrote'); }, { id: 'shot-a', rating: 5 });
  assert.equal(writes, 1);
  assert.equal(same.revision, 2);
});

test('a deleted shot id is not reused and an unknown coffee is not created', async () => {
  const document = diary();
  document.deleted.shots = ['shot-a'];
  await assert.rejects(
    () => commitShot(async () => document, async () => { throw new Error('wrote'); }, { id: 'shot-a', rating: 5 }),
    /borrada/,
  );
  await assert.rejects(
    () => commitShot(async () => diary(), async () => { throw new Error('wrote'); }, { ...created, coffee: 'No está' }),
    /No encontré ese café/,
  );
});

test('two coffees with the same name need a roaster', async () => {
  const document = diary({
    beans: [
      { id: 'bean-a', name: 'Huila', roaster: 'Sur' },
      { id: 'bean-b', name: 'Huila', roaster: 'Norte' },
    ],
  });
  await assert.rejects(
    () => commitShot(async () => document, async () => { throw new Error('wrote'); }, created),
    /más de un café/,
  );
  let stored;
  await commitShot(async () => structuredClone(document), async (backup) => {
    validateBackup(backup);
    stored = backup;
    return { revision: 2 };
  }, { ...created, roaster: 'Norte' });
  assert.equal(stored.shots.at(-1).beanId, 'bean-b');
  assert.equal(stored.beans.length, 2);
});

test('tags on an old taste scale are refused, and a current scale can move forward', async () => {
  const old = diary({
    schemaVersion: 12,
    shots: [{ id: 'shot-a', beanId: 'bean-a', createdAt: 1, dose: 18, output: 36, seconds: 20, grind: '10', notes: '', rating: 3, taste: { body: 8 } }],
  });
  await assert.rejects(
    () => commitShot(async () => old, async () => { throw new Error('wrote'); }, { ...created, tags: ['tarde'] }),
    /etiquetas/,
  );
  const current = diary({ schemaVersion: 16, shots: [{ id: 'shot-a', beanId: 'bean-a', createdAt: 1, dose: 18, output: 36, seconds: 20, grind: '10', notes: 'queda', rating: 3, taste: { body: 5 } }] });
  let stored;
  await commitShot(async () => current, async (backup) => {
    validateBackup(backup);
    stored = backup;
    return { revision: 2 };
  }, { ...created, tags: ['tarde'] });
  assert.equal(stored.schemaVersion, 20);
  assert.equal(stored.shots[0].notes, 'queda');
  assert.deepEqual(stored.shots[1].tags, ['tarde']);
});

function diary(extra = {}) {
  return {
    revision: 1,
    backup: {
      format: 'coffee-dial-backup', schemaVersion: extra.schemaVersion ?? 20, exportedAt: '2026-01-01T00:00:00.000Z',
      beans: extra.beans ?? [{ id: 'bean-a', name: 'Huila', roaster: 'Sur' }],
      shots: extra.shots ?? [{
        id: 'shot-a', beanId: 'bean-a', createdAt: Date.parse('2026-12-01T15:00:00.000Z'),
        dose: 18, output: 36, seconds: 28, grind: '12', notes: 'queda', rating: 4, tags: ['Andrea'],
      }],
      recipes: [{ id: 'recipe-a', name: 'Mañana', beanName: 'Huila', roaster: 'Sur', dose: 18, output: 36, grind: '10' }],
      machines: [{ id: 'machine-1', name: 'La Marzocco', type: 'Espresso', year: '2018' }],
      cups: [], grinders: [],
    },
    deleted: { shots: extra.deleted ?? [] },
  };
}
