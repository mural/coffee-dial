// One recipe written onto the account snapshot. Other records stay. A changed recipe is not overwritten.
const FOAM = new Set(['NONE', 'LOW', 'MEDIUM', 'HIGH']);

export async function commitRecipe(read, write, input) {
  const id = input?.id == null || input.id === '' ? crypto.randomUUID() : checkedId(input.id);
  const recipe = normalizeRecipe(input, id);
  const updating = input?.id != null && input.id !== '';
  let basis;
  for (let attempt = 0; attempt < 3; attempt++) {
    const document = await read();
    const deleted = new Set(document?.deleted?.recipes || []);
    if (deleted.has(id)) throw new Error('Esa receta fue borrada. Guardá una nueva, sin reutilizar el id.');
    const current = (document?.backup?.recipes || []).find(item => item?.id === id) || null;
    if (updating && !current) throw new Error('No encontré esa receta.');
    if (!updating && current) throw new Error('No pude crear la receta.');
    if (basis !== undefined && recipeKey(current) !== basis) {
      return { conflict: true, current, attempted: recipe };
    }
    basis = recipeKey(current);
    const result = await write(withRecipe(document.backup, recipe), document.revision);
    if (!result?.conflict) return { recipe, revision: result.revision };
  }
  throw new Error('La copia cambió mientras guardaba. Probá de nuevo.');
}

function withRecipe(backup, recipe) {
  const next = structuredClone(backup);
  next.recipes ??= [];
  let version = next.schemaVersion;
  if (!Number.isInteger(version) || version < 11) version = 11;
  if (recipe.milkFoam != null && version < 15) {
    if (version < 14 && !tasteFitsCurrentScale(next)) throw new Error('Esta cuenta todavía no puede guardar la espuma.');
    version = 15;
  }
  next.schemaVersion = version;
  next.exportedAt = new Date().toISOString();
  const index = next.recipes.findIndex(item => item?.id === recipe.id);
  if (index >= 0) next.recipes[index] = recipe;
  else next.recipes.push(recipe);
  return next;
}

function tasteFitsCurrentScale(backup) {
  return (backup.shots || []).every(shot => !shot?.taste || ['body', 'acidity', 'bitterness'].every(key => {
    const value = shot.taste[key];
    return value == null || (Number.isInteger(value) && value >= 1 && value <= 5);
  }));
}

function normalizeRecipe(input, id) {
  if (!input || typeof input !== 'object' || Array.isArray(input)) throw new Error('La receta está vacía.');
  const beanName = requiredText(input.beanName ?? input.coffee, 'El café');
  const recipe = {
    id,
    name: requiredText(input.name, 'El nombre', 100),
    beanName,
    roaster: optionalText(input.roaster) ?? '',
    dose: requiredNumber(input.dose, 0.1, 100, 'La dosis'),
    output: requiredNumber(input.output, 0.1, 1000, 'La salida'),
    grind: requiredText(input.grind, 'La molienda'),
  };
  const temperature = optionalNumber(input.temperature, 1, 100, 'La temperatura');
  if (temperature != null) recipe.temperature = temperature;
  const milk = optionalNumber(input.milk, 1, 999, 'La leche');
  if (milk != null) recipe.milk = milk;
  const extraWater = optionalNumber(input.extraWater, 1, 1000, 'El agua');
  if (extraWater != null) recipe.extraWater = extraWater;
  for (const key of ['machine', 'grinder', 'cup']) {
    const value = optionalText(input[key]);
    if (value != null) recipe[key] = value;
  }
  const style = optionalText(input.style, 100);
  if (style != null) recipe.style = style;
  if (input.milkFoam != null && input.milkFoam !== '') {
    if (!FOAM.has(input.milkFoam)) throw new Error('La espuma tiene que ser NONE, LOW, MEDIUM o HIGH.');
    recipe.milkFoam = input.milkFoam;
  }
  return recipe;
}

function checkedId(value) {
  if (typeof value !== 'string' || !value.trim() || value.trim() !== value || value.length > 200) throw new Error('El id de la receta no es válido.');
  return value;
}

function requiredText(value, label, max = 10000) {
  if (typeof value !== 'string' || !value.trim() || value.length > max) throw new Error(`${label} es obligatorio.`);
  return value.trim();
}

function optionalText(value, max = 10000) {
  if (value == null || value === '') return null;
  if (typeof value !== 'string') throw new Error('Hay un texto de la receta que no entra.');
  const trimmed = value.trim();
  if (!trimmed) return null;
  if (trimmed.length > max) throw new Error('Hay un texto de la receta que no entra.');
  return trimmed;
}

function requiredNumber(value, min, max, label) {
  const number = asNumber(value);
  if (number == null || number < min || number > max) throw new Error(`${label} tiene que estar entre ${min} y ${max}.`);
  return number;
}

function optionalNumber(value, min, max, label) {
  if (value == null || value === '') return null;
  const number = asNumber(value);
  if (number == null || number < min || number > max) throw new Error(`${label} tiene que estar entre ${min} y ${max}.`);
  return number;
}

function asNumber(value) {
  const number = typeof value === 'number' ? value : typeof value === 'string' && value.trim() ? Number(value) : NaN;
  return Number.isFinite(number) ? number : null;
}

function recipeKey(recipe) {
  return JSON.stringify(recipe);
}
