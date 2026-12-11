import { test } from 'node:test';
import assert from 'node:assert/strict';
import { commitRecipe } from '../src/recipe.js';

const recipeInput = { name: 'Huila de tarde', coffee: 'Huila', roaster: 'Sur', dose: 18, output: 36, grind: '12' };

test('a new recipe keeps the other records and retries when another edit landed first', async () => {
  const document = base();
  let writes = 0;
  const saved = await commitRecipe(async () => structuredClone(document), async (backup, revision) => {
    writes += 1;
    if (writes === 1) {
      document.revision = 2;
      document.backup.beans.push({ id: 'new', name: 'Otro', roaster: '' });
      return { conflict: true };
    }
    assert.equal(revision, 2);
    document.revision = 3;
    document.backup = backup;
    return document;
  }, recipeInput);
  assert.equal(saved.revision, 3);
  assert.equal(document.backup.beans.map(bean => bean.name).join(','), 'Huila,Otro');
  assert.equal(document.backup.shots[0].notes, 'queda');
  assert.equal(document.backup.recipes.map(recipe => recipe.name).join(','), 'Mañana,Huila de tarde');
  assert.equal(document.backup.recipes[1].notes, undefined);
  assert.equal(document.backup.schemaVersion, 20);
});

test('a changed recipe is returned instead of overwritten', async () => {
  const document = base([{ id: 'recipe-1', name: 'Mañana', beanName: 'Huila', roaster: 'Sur', dose: 18, output: 36, grind: '12' }]);
  let writes = 0;
  const outcome = await commitRecipe(async () => structuredClone(document), async () => {
    writes += 1;
    document.revision = 2;
    document.backup.recipes[0] = { ...document.backup.recipes[0], name: 'Cambió en el teléfono' };
    return { conflict: true };
  }, { ...recipeInput, id: 'recipe-1', name: 'Desde el asistente' });
  assert.equal(writes, 1);
  assert.equal(outcome.conflict, true);
  assert.equal(outcome.current.name, 'Cambió en el teléfono');
  assert.equal(outcome.attempted.name, 'Desde el asistente');
  assert.equal(document.backup.recipes[0].name, 'Cambió en el teléfono');
});

test('a deleted recipe id is not reused', async () => {
  const document = base();
  document.deleted.recipes = ['recipe-1'];
  await assert.rejects(
    () => commitRecipe(async () => document, async () => { throw new Error('wrote'); }, { ...recipeInput, id: 'recipe-1' }),
    /borrada/,
  );
});

test('foam on an old taste scale is refused', async () => {
  const document = base([], { schemaVersion: 12, shots: [{ id: 's', taste: { body: 8 } }] });
  await assert.rejects(
    () => commitRecipe(async () => document, async () => { throw new Error('wrote'); }, { ...recipeInput, milkFoam: 'LOW' }),
    /espuma/,
  );
});

function base(recipes = [{ id: 'old', name: 'Mañana', beanName: 'Huila', roaster: 'Sur', dose: 18, output: 36, grind: '10' }], extra = {}) {
  return {
    revision: 1,
    backup: {
      format: 'coffee-dial-backup', schemaVersion: extra.schemaVersion ?? 20, exportedAt: '2026-01-01T00:00:00.000Z',
      beans: [{ id: 'b', name: 'Huila', roaster: 'Sur' }],
      shots: extra.shots ?? [{ id: 's', notes: 'queda' }],
      recipes, machines: [], cups: [], grinders: [],
    },
    deleted: { recipes: [] },
  };
}
