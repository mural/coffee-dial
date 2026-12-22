// Versioned snapshot CAS. Tombstones are permanent: UUIDs must never be reused.
export const emptyBackup = () => ({ format: 'coffee-dial-backup', schemaVersion: 1, exportedAt: new Date().toISOString(), beans: [], shots: [], machines: [], cups: [], grinders: [], recipes: [] });
export const emptySync = () => ({ protocol: 2, revision: 0, backup: emptyBackup(), deleted: { beans: [], shots: [], machines: [], cups: [], grinders: [], recipes: [], brewDefaults: [] } });
export function validateBackup(b) {
  if (!b || b.format !== 'coffee-dial-backup' || ![1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21].includes(b.schemaVersion) || !Number.isFinite(Date.parse(b.exportedAt))) throw new Error('invalid_backup');
  const text = (v, max = 10000) => typeof v === 'string' && v.length <= max;
  const id = v => text(v, 200) && v.trim().length > 0;
  const positive = v => typeof v === 'number' && Number.isFinite(v) && v > 0;
  b.scales ??= [];
  b.machines ??= [];
  b.cups ??= [];
  b.grinders ??= [];
  b.recipes ??= [];
  b.brewDefaults ??= [];
  b.brewAmounts ??= {};
  for (const kind of ['beans', 'shots', 'machines', 'cups', 'grinders', 'recipes', 'brewDefaults', 'scales']) {
    if (!Array.isArray(b[kind]) || b[kind].length > 50000 || b[kind].some(x => !x || !id(x.id)) || new Set(b[kind].map(x => x.id)).size !== b[kind].length) throw new Error('invalid_ids');
  }
  if (b.brewDefaults.length > 4 || b.brewDefaults.some(x => b.schemaVersion < 12 ||
    !['beans', 'machines', 'grinders', 'cups'].includes(x.id) ||
    (x.selectedId != null && !id(x.selectedId)))) throw new Error('invalid_brew_default');
  const amounts = b.brewAmounts;
  const amount = (value, min, max) => value == null || (typeof value === 'number' && Number.isFinite(value) && value >= min && value <= max);
  if (typeof amounts !== 'object' || Array.isArray(amounts) ||
    !amount(amounts.doseGrams, 0.1, 100) || !amount(amounts.waterMl, 1, 1000) || !amount(amounts.milkMl, 1, 999) ||
    (b.schemaVersion < 21 && (amounts.doseGrams != null || amounts.waterMl != null || amounts.milkMl != null))) {
    throw new Error('invalid_brew_amounts');
  }
  if (b.beans.some(x => x.archived !== undefined && typeof x.archived !== 'boolean')) throw new Error('invalid_bean');
  if (b.beans.some(x => x.photo != null && (b.schemaVersion < 5 ||
    typeof x.photo !== 'object' || !/^[a-f0-9-]{36}$/.test(x.photo.id) || x.photo.jpeg != null))) throw new Error('invalid_photo');
  if (b.shots.some(x => x.firstDrop != null && (b.schemaVersion < 6 || typeof x.firstDrop !== 'number' || !Number.isFinite(x.firstDrop) || x.firstDrop < 0 || x.firstDrop > x.seconds))) throw new Error('invalid_shot');
  if (b.shots.some(x => x.taste != null && (b.schemaVersion < 7 || typeof x.taste !== 'object' || Array.isArray(x.taste) ||
    (x.taste.impression != null && !['TOO_SOUR', 'TOO_BITTER', 'WEAK', 'BALANCED', 'TOO_STRONG'].includes(x.taste.impression)) ||
    ['body', 'acidity', 'bitterness'].some(k => x.taste[k] != null && (!Number.isInteger(x.taste[k]) || x.taste[k] < (b.schemaVersion >= 14 ? 1 : 0) || x.taste[k] > (b.schemaVersion >= 14 ? 5 : 10)))))) throw new Error('invalid_shot');
  const optionalChoice = (value, choices) => value == null || choices.includes(value);
  if (b.shots.some(x => x.dialIn != null && (b.schemaVersion < 8 || typeof x.dialIn !== 'object' || Array.isArray(x.dialIn) ||
    !optionalChoice(x.dialIn.roast, ['LIGHT','MEDIUM','DARK','UNKNOWN']) ||
    !optionalChoice(x.dialIn.method, ['ESPRESSO','FILTER','MOKA','OTHER']) ||
    !optionalChoice(x.dialIn.goal, ['STRONGER','BALANCED','MILDER']) ||
    !optionalChoice(x.dialIn.tasteBasis, ['ESPRESSO','FINISHED_DRINK']) ||
    (x.dialIn.grinder !== undefined && !text(x.dialIn.grinder, 200)) ||
    (x.dialIn.favorite !== undefined && typeof x.dialIn.favorite !== 'boolean') ||
    (x.dialIn.previousShotId != null && (!id(x.dialIn.previousShotId) || x.dialIn.previousShotId === x.id))))) throw new Error('invalid_shot');
  if (b.recipes.some(x => b.schemaVersion < 11 || !text(x.name, 100) || !x.name.trim() ||
    !text(x.beanName) || !x.beanName.trim() || !text(x.roaster) || !text(x.grind) || !x.grind.trim() ||
    !positive(x.dose) || x.dose < 0.1 || x.dose > 100 || !positive(x.output) || x.output < 0.1 || x.output > 1000 ||
    (x.temperature != null && (!positive(x.temperature) || x.temperature < 1 || x.temperature > 100)) ||
    (x.milk != null && (!positive(x.milk) || x.milk < 1 || x.milk > 999)) ||
    (x.extraWater != null && (!positive(x.extraWater) || x.extraWater < 1 || x.extraWater > 1000)) ||
    ['machine', 'grinder', 'cup'].some(k => x[k] != null && !text(x[k])) ||
    (x.style != null && !text(x.style, 100)))) throw new Error('invalid_recipe');
  const foamOptions = ['NONE', 'LOW', 'MEDIUM', 'HIGH'];
  if ([...b.shots, ...b.recipes].some(x => x.milkFoam != null &&
    (b.schemaVersion < 15 || !foamOptions.includes(x.milkFoam)))) throw new Error('invalid_milk_foam');
  const beans = new Set(b.beans.map(x => x.id));
  if (b.beans.some(x => !text(x.name) || !x.name.trim() || !text(x.roaster) || (x.roastDate != null && (b.schemaVersion < 14 || !Number.isSafeInteger(x.roastDate) || x.roastDate < 0 || x.roastDate > 253402300799999)) || (x.origin != null && (b.schemaVersion < 14 || !text(x.origin))) || (x.process != null && (b.schemaVersion < 14 || !text(x.process))) || (x.bagWeightGrams != null && (b.schemaVersion < 14 || !positive(x.bagWeightGrams))) || (x.externalDoseGrams != null && (b.schemaVersion < 17 || typeof x.externalDoseGrams !== 'number' || !Number.isFinite(x.externalDoseGrams) || x.externalDoseGrams < 0 || x.externalDoseGrams > 100000)))) throw new Error('invalid_bean');
  if (b.machines.some(x => !text(x.name) || !x.name.trim() || !text(x.type) || !text(x.year))) throw new Error('invalid_machine');
  if (b.cups.some(x => !text(x.name) || !x.name.trim() || (x.weight != null && !positive(x.weight)) || (x.capacity != null && (b.schemaVersion < 13 || !positive(x.capacity))))) throw new Error('invalid_cup');
  if (b.grinders.some(x => !text(x.name) || !x.name.trim() || !text(x.type) || !x.type.trim())) throw new Error('invalid_grinder');
  if (b.shots.some(x => !beans.has(x.beanId) || !Number.isSafeInteger(x.createdAt) || x.createdAt < 0 || x.createdAt > 253402300799999 || !positive(x.dose) || !positive(x.output) || !positive(x.seconds) || !text(x.grind) || !x.grind.trim() || !text(x.notes, 1000000) || !Number.isInteger(x.rating) || x.rating < 1 || x.rating > 5 || (x.temperature != null && !positive(x.temperature)) || (x.milk != null && (!positive(x.milk) || x.milk < 1 || x.milk > 999)) || (x.machine != null && !text(x.machine)) || (x.cup != null && !text(x.cup)) || (x.extraWater != null && (!positive(x.extraWater) || x.extraWater < 1 || x.extraWater > 1000)) || (x.style != null && !text(x.style, 100)) || (b.schemaVersion < 2 && (x.extraWater != null || x.style != null)))) throw new Error('invalid_shot');
  const machineIds = new Set(b.machines.map(x => x.id));
  const cupIds = new Set(b.cups.map(x => x.id));
  if (b.grinders.some(x => (x.adjustmentMode != null && (b.schemaVersion < 16 || !['TURNS', 'CLICKS', 'STEPLESS', 'MACRO_MICRO', 'FREE'].includes(x.adjustmentMode))) || (x.calibration != null && (b.schemaVersion < 16 || typeof x.calibration !== 'string' || x.calibration.length > 1000)))) throw new Error('invalid_grinder_profile');
  if (b.cups.some(x => x.photo != null && (b.schemaVersion < 18 || typeof x.photo !== 'object' || !/^[a-f0-9-]{36}$/.test(x.photo.id) || x.photo.jpeg != null))) throw new Error('invalid_photo');
  if (b.scales.some(x => b.schemaVersion < 19 || !text(x.name, 200) || !x.name.trim() || (x.brandModel !== undefined && !text(x.brandModel, 200)) || (x.notes !== undefined && !text(x.notes, 2000)))) throw new Error('invalid_scale');
  const tagsOk = shot => {
    if (shot.tags == null) return true;
    if (!Array.isArray(shot.tags) || shot.tags.length > 12) return false;
    if (b.schemaVersion < 20 && shot.tags.length > 0) return false;
    const seen = new Set();
    for (const tag of shot.tags) {
      if (typeof tag !== 'string' || !tag.trim() || tag !== tag.trim() || tag.length > 40 || /\s{2,}/.test(tag)) return false;
      const key = tag.toLowerCase();
      if (seen.has(key)) return false;
      seen.add(key);
    }
    return true;
  };
  if (b.shots.some(shot => !tagsOk(shot))) throw new Error('invalid_shot_tags');
  const grinderIds = new Set(b.grinders.map(x => x.id));
  if (b.schemaVersion < 12) delete b.brewDefaults;
  if (b.shots.some(x => (x.machineId != null || x.cupId != null) && b.schemaVersion < 9 ||
    (x.machineId != null && (!id(x.machineId) || !machineIds.has(x.machineId))) ||
    (x.cupId != null && (!id(x.cupId) || !cupIds.has(x.cupId))) ||
    (x.grinder != null && (b.schemaVersion < 10 || !text(x.grinder))) ||
    (x.grinderId != null && (b.schemaVersion < 10 || !id(x.grinderId) || !grinderIds.has(x.grinderId))))) throw new Error('invalid_shot');
}
export async function updateSync(storage, input) {
  if (!input || typeof input !== 'object') throw new Error('invalid_protocol');
  // Kotlin clients historically omitted values equal to serializer defaults.
  input.protocol ??= 2;
  if (input.force !== undefined && typeof input.force !== 'boolean') throw new Error('invalid_protocol');
  validateBackup(input.backup);
  if (input.protocol !== 2 || !Number.isSafeInteger(input.baseRevision) || input.baseRevision < 0) throw new Error('invalid_protocol');
  return storage.transaction(async tx => {
    const previous = await tx.get('sync_v2') || emptySync();
    if (input.backup.schemaVersion < previous.backup.schemaVersion) throw new Error("backup_upgrade_required");
    if (previous.revision !== input.baseRevision) return { conflict: true };
    const deleted = {};
    for (const kind of ['beans', 'shots', 'machines', 'cups', 'grinders', 'recipes', 'brewDefaults', 'scales']) {
      // Preference keys identify slots, not deletable UUID records; they may be selected again.
      if (kind === 'brewDefaults') { deleted[kind] = []; continue; }
      const tombstones = new Set(previous.deleted[kind] || []);
      const ids = new Set(input.backup[kind].map(x => x.id));
      if (!input.force && [...ids].some(id => tombstones.has(id))) return { conflict: true };
      for (const record of previous.backup[kind] || []) if (!ids.has(record.id)) tombstones.add(record.id);
      if (input.force) for (const id of ids) tombstones.delete(id);
      deleted[kind] = [...tombstones].sort();
    }
    const next = { protocol: 2, revision: previous.revision + 1, backup: input.backup, deleted };
    if (new TextEncoder().encode(JSON.stringify(next)).length > 1500000) throw new Error('sync_capacity');
    await tx.put('sync_v2', next);
    return next;
  });
}

export async function seedLegacy(storage, backup) {
  backup.scales ??= [];
  backup.machines ??= [];
  backup.cups ??= [];
  backup.grinders ??= [];
  backup.recipes ??= [];
  validateBackup(backup);
  return storage.transaction(async tx => {
    const existing = await tx.get('sync_v2');
    if (existing) return existing;
    const next = { ...emptySync(), revision: 1, backup };
    if (new TextEncoder().encode(JSON.stringify(next)).length > 1500000) throw new Error('sync_capacity');
    await tx.put('sync_v2', next);
    return next;
  });
}
