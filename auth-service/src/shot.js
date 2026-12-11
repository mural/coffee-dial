// One shot written onto the account snapshot. Coffees, recipes and equipment stay.
// A changed shot is not overwritten, and a tombstone is not reused.
const FOAM = new Set(['NONE', 'LOW', 'MEDIUM', 'HIGH']);
const IMPRESSIONS = new Set(['TOO_SOUR', 'TOO_BITTER', 'WEAK', 'BALANCED', 'TOO_STRONG']);
const ROAST = new Set(['LIGHT', 'MEDIUM', 'DARK', 'UNKNOWN']);
const METHOD = new Set(['ESPRESSO', 'FILTER', 'MOKA', 'OTHER']);
const GOAL = new Set(['STRONGER', 'BALANCED', 'MILDER']);
const BASIS = new Set(['ESPRESSO', 'FINISHED_DRINK']);
const DATA_FIELDS = ['beanId', 'createdAt', 'dose', 'output', 'seconds', 'grind', 'rating', 'temperature', 'milk', 'machine', 'machineId', 'cup', 'cupId', 'grinder', 'grinderId', 'extraWater', 'style', 'firstDrop', 'taste', 'dialIn', 'milkFoam', 'tags'];

export async function commitShot(read, write, input, now = Date.now()) {
  if (!input || typeof input !== 'object' || Array.isArray(input)) throw new Error('La extracción está vacía.');
  const updating = input.id != null && input.id !== '';
  const id = updating ? checkedId(input.id, 'El id de la extracción no es válido.') : crypto.randomUUID();
  let basis;
  let attempted;
  for (let attempt = 0; attempt < 3; attempt++) {
    const document = await read();
    const backup = document?.backup;
    if (!backup) throw new Error('No pude leer el diario.');
    const deleted = new Set(document?.deleted?.shots || []);
    if (deleted.has(id)) throw new Error('Esa extracción fue borrada. Guardá una nueva, sin reutilizar el id.');
    const current = (backup.shots || []).find(item => item?.id === id) || null;
    if (updating && !current) throw new Error('No encontré esa extracción.');
    if (!updating && current) throw new Error('No pude crear la extracción.');
    if (basis !== undefined && shotKey(current) !== basis) {
      return { conflict: true, current: current ? presentShot(backup, current) : null, attempted };
    }
    const shot = buildShot(backup, input, id, current, now);
    if (current && shotKey(current) === shotKey(shot)) {
      return { shot: presentShot(backup, current), revision: document.revision };
    }
    basis = shotKey(current);
    attempted = presentShot(backup, shot);
    const next = withShot(backup, shot);
    const result = await write(next, document.revision);
    if (!result?.conflict) return { shot: presentShot(next, shot), revision: result.revision };
  }
  throw new Error('La copia cambió mientras guardaba. Probá de nuevo.');
}

function buildShot(backup, input, id, current, now) {
  const shot = current ? storedBase(current) : { id, notes: '', rating: 3 };
  shot.id = id;
  shot.beanId = resolveBean(backup, input, current);
  const created = field(input, 'createdAt', 'at');
  shot.createdAt = created.present ? parseTime(created.value) : (current ? shot.createdAt : now);
  if (field(input, 'dose').present || !current) shot.dose = requiredNumber(field(input, 'dose').value, 0.1, 100, 'La dosis');
  if (field(input, 'output').present || !current) shot.output = requiredNumber(field(input, 'output').value, 0.1, 1000, 'La salida');
  if (field(input, 'seconds').present || !current) shot.seconds = requiredNumber(field(input, 'seconds').value, 0.1, 600, 'El tiempo');
  if (field(input, 'grind').present || !current) shot.grind = requiredText(field(input, 'grind').value, 'La molienda');
  if (field(input, 'rating').present) shot.rating = requiredRating(field(input, 'rating').value);
  else if (!current) shot.rating = 3;
  if (field(input, 'notes').present) shot.notes = optionalText(field(input, 'notes').value, 1000000) ?? '';
  assignOptional(shot, input, 'temperature', 1, 100, 'La temperatura');
  assignOptional(shot, input, 'milk', 1, 999, 'La leche');
  assignOptional(shot, input, 'extraWater', 1, 1000, 'El agua');
  const first = field(input, 'firstDrop');
  if (first.present) {
    if (first.value == null || first.value === '') delete shot.firstDrop;
    else {
      const value = requiredNumber(first.value, 0, shot.seconds, 'La primera gota');
      if (value > shot.seconds) throw new Error('La primera gota no puede pasar el tiempo total.');
      shot.firstDrop = value;
    }
  } else if (shot.firstDrop != null && shot.firstDrop > shot.seconds) {
    throw new Error('La primera gota no puede pasar el tiempo total.');
  }
  const style = field(input, 'style');
  if (style.present) {
    const value = optionalText(style.value, 100);
    if (value) shot.style = value;
    else delete shot.style;
  }
  const foam = field(input, 'milkFoam');
  if (foam.present) {
    if (foam.value == null || foam.value === '') delete shot.milkFoam;
    else if (!FOAM.has(foam.value)) throw new Error('La espuma tiene que ser NONE, LOW, MEDIUM o HIGH.');
    else shot.milkFoam = foam.value;
  }
  const tags = field(input, 'tags');
  if (tags.present) {
    const normalized = normalizeTags(tags.value);
    if (normalized.length) shot.tags = normalized;
    else delete shot.tags;
  }
  const taste = field(input, 'taste');
  if (taste.present) {
    const value = normalizeTaste(taste.value);
    if (value) shot.taste = value;
    else delete shot.taste;
  }
  const dial = field(input, 'dialIn');
  if (dial.present) {
    const value = normalizeDialIn(dial.value, id, backup.shots || []);
    if (value) shot.dialIn = value;
    else delete shot.dialIn;
  }
  applyEquipment(shot, input, 'machine', 'machineId', backup.machines || [], 'No encontré esa máquina. El catálogo queda como está.');
  applyEquipment(shot, input, 'cup', 'cupId', backup.cups || [], 'No encontré esa taza. El catálogo queda como está.');
  applyEquipment(shot, input, 'grinder', 'grinderId', backup.grinders || [], 'No encontré ese molino. El catálogo queda como está.');
  return shot;
}

function withShot(backup, shot) {
  const next = structuredClone(backup);
  next.shots ??= [];
  let version = Number.isInteger(next.schemaVersion) ? next.schemaVersion : 1;
  const need = requiredSchema(shot);
  if (need > version) {
    if (version < 14 && need >= 14 && !tasteFits(next)) {
      throw new Error(need >= 20 && shot.tags?.length ? 'Esta cuenta todavía no puede guardar etiquetas.' : 'Esta cuenta todavía no puede guardar la espuma.');
    }
    version = need;
  }
  next.schemaVersion = version;
  next.exportedAt = new Date().toISOString();
  const index = next.shots.findIndex(item => item?.id === shot.id);
  if (index >= 0) next.shots[index] = shot;
  else next.shots.push(shot);
  return next;
}

function requiredSchema(shot) {
  let version = 1;
  if (shot.extraWater != null || shot.style != null) version = Math.max(version, 2);
  if (shot.firstDrop != null) version = Math.max(version, 6);
  if (shot.taste != null) version = Math.max(version, 7);
  if (shot.dialIn != null) version = Math.max(version, 8);
  if (shot.machineId != null || shot.cupId != null) version = Math.max(version, 9);
  if (shot.grinder != null || shot.grinderId != null) version = Math.max(version, 10);
  if (shot.milkFoam != null) version = Math.max(version, 15);
  if (shot.tags?.length) version = Math.max(version, 20);
  return version;
}

function tasteFits(backup) {
  return (backup.shots || []).every(shot => !shot?.taste || ['body', 'acidity', 'bitterness'].every(key => {
    const value = shot.taste[key];
    return value == null || (Number.isInteger(value) && value >= 1 && value <= 5);
  }));
}

function resolveBean(backup, input, current) {
  const coffee = input.coffee;
  const fromObject = coffee && typeof coffee === 'object' && !Array.isArray(coffee) ? coffee : null;
  const id = cleanId(input.beanId) || cleanId(fromObject?.id);
  const name = typeof coffee === 'string' ? coffee : (typeof input.beanName === 'string' ? input.beanName : fromObject?.name);
  const roaster = typeof input.roaster === 'string' ? input.roaster : fromObject?.roaster;
  if (!id && (typeof name !== 'string' || !name.trim())) {
    if (current?.beanId) return current.beanId;
    throw new Error('El café es obligatorio.');
  }
  const beans = backup.beans || [];
  if (id) {
    const bean = beans.find(item => item?.id === id);
    if (!bean) throw new Error('No encontré ese café. El catálogo queda como está.');
    return bean.id;
  }
  const named = name.trim();
  const byId = beans.find(item => item?.id === named);
  if (byId) return byId.id;
  let matches = beans.filter(item => fold(item?.name) === fold(named));
  if (typeof roaster === 'string' && roaster.trim()) matches = matches.filter(item => fold(item?.roaster) === fold(roaster));
  if (matches.length === 1) return matches[0].id;
  if (matches.length === 0) throw new Error('No encontré ese café. El catálogo queda como está.');
  throw new Error('Hay más de un café con ese nombre. Indicá el id o el tostador.');
}

function applyEquipment(shot, input, textKey, idKey, catalog, missing) {
  const text = field(input, textKey);
  const id = field(input, idKey);
  if (!text.present && !id.present) return;
  const blankText = !text.present || text.value == null || text.value === '';
  const blankId = !id.present || id.value == null || id.value === '';
  if (blankText && blankId) {
    delete shot[textKey];
    delete shot[idKey];
    return;
  }
  if (!blankId) {
    const checked = checkedId(id.value, 'El equipo no es válido.');
    const item = catalog.find(entry => entry?.id === checked);
    if (!item) throw new Error(missing);
    shot[idKey] = item.id;
    shot[textKey] = blankText ? item.name : requiredText(text.value, 'El nombre');
    return;
  }
  const label = requiredText(text.value, 'El nombre');
  const matches = catalog.filter(entry => fold(entry?.name) === fold(label));
  shot[textKey] = matches.length === 1 ? matches[0].name : label;
  if (matches.length === 1) shot[idKey] = matches[0].id;
  else delete shot[idKey];
}

function presentShot(backup, shot) {
  const bean = (backup.beans || []).find(item => item?.id === shot.beanId);
  const notes = typeof shot.notes === 'string' ? shot.notes : '';
  return {
    id: shot.id,
    at: new Date(shot.createdAt).toISOString(),
    coffee: bean
      ? { id: bean.id, name: bean.name ?? '', roaster: bean.roaster ?? '', origin: bean.origin ?? null }
      : { id: shot.beanId, name: '', roaster: '', origin: null },
    dose: shot.dose,
    output: shot.output,
    ratio: shot.dose ? Math.round((shot.output / shot.dose) * 100) / 100 : null,
    seconds: shot.seconds,
    grind: shot.grind ?? '',
    temperature: shot.temperature ?? null,
    firstDrop: shot.firstDrop ?? null,
    rating: shot.rating,
    notes: notes.length > 1000 ? notes.slice(0, 1000) : notes,
    notesTruncated: notes.length > 1000,
    tags: Array.isArray(shot.tags) ? shot.tags : [],
    taste: shot.taste ?? null,
    style: shot.style ?? null,
    milk: shot.milk ?? null,
    milkFoam: shot.milkFoam ?? null,
    extraWater: shot.extraWater ?? null,
    machine: shot.machine ?? null,
    machineId: shot.machineId ?? null,
    grinder: shot.grinder ?? null,
    grinderId: shot.grinderId ?? null,
    cup: shot.cup ?? null,
    cupId: shot.cupId ?? null,
    dialIn: shot.dialIn ?? null,
  };
}

function storedBase(current) {
  const shot = { id: current.id, notes: typeof current.notes === 'string' ? current.notes : '' };
  for (const key of DATA_FIELDS) if (current[key] != null) shot[key] = structuredClone(current[key]);
  return shot;
}

function shotKey(shot) {
  if (!shot) return '';
  const copy = { id: shot.id, notes: typeof shot.notes === 'string' ? shot.notes : '' };
  for (const key of DATA_FIELDS) if (shot[key] != null) copy[key] = shot[key];
  return JSON.stringify(copy);
}

function normalizeTags(value) {
  if (value == null) return [];
  if (!Array.isArray(value)) throw new Error('Las etiquetas tienen que ser una lista.');
  const seen = new Set();
  const tags = [];
  for (const raw of value) {
    if (typeof raw !== 'string') throw new Error('Las etiquetas tienen que ser texto.');
    const tag = raw.trim().replace(/\s+/g, ' ');
    if (!tag) continue;
    if (tag.length > 40) throw new Error('Cada etiqueta puede tener hasta 40 caracteres.');
    const key = fold(tag);
    if (seen.has(key)) continue;
    seen.add(key);
    tags.push(tag);
  }
  if (tags.length > 12) throw new Error('Una extracción puede tener hasta 12 etiquetas.');
  return tags;
}

function normalizeTaste(value) {
  if (value == null || value === '') return null;
  if (typeof value !== 'object' || Array.isArray(value)) throw new Error('El perfil de sabor no entra.');
  const taste = {};
  if (value.impression != null && value.impression !== '') {
    if (!IMPRESSIONS.has(value.impression)) throw new Error('La impresión tiene que ser TOO_SOUR, TOO_BITTER, WEAK, BALANCED o TOO_STRONG.');
    taste.impression = value.impression;
  }
  for (const key of ['body', 'acidity', 'bitterness']) {
    if (value[key] == null || value[key] === '') continue;
    const score = asNumber(value[key]);
    if (!Number.isInteger(score) || score < 1 || score > 5) throw new Error('El perfil de sabor va de 1 a 5.');
    taste[key] = score;
  }
  return Object.keys(taste).length ? taste : null;
}

function normalizeDialIn(value, shotId, shots) {
  if (value == null || value === '') return null;
  if (typeof value !== 'object' || Array.isArray(value)) throw new Error('El dial-in no entra.');
  const dial = {};
  const choice = (key, allowed, label) => {
    if (value[key] == null || value[key] === '') return;
    if (!allowed.has(value[key])) throw new Error(label);
    dial[key] = value[key];
  };
  choice('roast', ROAST, 'El tueste del dial-in no entra.');
  choice('method', METHOD, 'El método del dial-in no entra.');
  choice('goal', GOAL, 'El objetivo del dial-in no entra.');
  choice('tasteBasis', BASIS, 'La base del dial-in no entra.');
  if (value.grinder != null && value.grinder !== '') {
    const grinder = optionalText(value.grinder, 200);
    if (grinder) dial.grinder = grinder;
  }
  if (value.favorite === true) dial.favorite = true;
  if (value.previousShotId != null && value.previousShotId !== '') {
    const previous = checkedId(value.previousShotId, 'El id de la extracción anterior no es válido.');
    if (previous === shotId) throw new Error('El dial-in no puede apuntar a la misma extracción.');
    if (!shots.some(item => item?.id === previous)) throw new Error('No encontré la extracción anterior del dial-in.');
    dial.previousShotId = previous;
  }
  return Object.keys(dial).length ? dial : null;
}

function assignOptional(shot, input, key, min, max, label) {
  const item = field(input, key);
  if (!item.present) return;
  if (item.value == null || item.value === '') delete shot[key];
  else shot[key] = requiredNumber(item.value, min, max, label);
}

function field(input, ...keys) {
  for (const key of keys) {
    if (Object.prototype.hasOwnProperty.call(input, key)) return { present: true, value: input[key] };
  }
  return { present: false, value: undefined };
}

function checkedId(value, message) {
  if (typeof value !== 'string' || !value.trim() || value.trim() !== value || value.length > 200) throw new Error(message);
  return value;
}

function cleanId(value) {
  return typeof value === 'string' && value.trim() && value.trim() === value && value.length <= 200 ? value : '';
}

function requiredText(value, label, max = 10000) {
  if (typeof value !== 'string' || !value.trim() || value.length > max) throw new Error(`${label} es obligatorio.`);
  return value.trim();
}

function optionalText(value, max = 10000) {
  if (value == null || value === '') return null;
  if (typeof value !== 'string') throw new Error('Hay un texto de la extracción que no entra.');
  const trimmed = value.trim();
  if (!trimmed) return null;
  if (trimmed.length > max) throw new Error('Hay un texto de la extracción que no entra.');
  return trimmed;
}

function requiredRating(value) {
  const score = asNumber(value);
  if (!Number.isInteger(score) || score < 1 || score > 5) throw new Error('El puntaje tiene que ser un entero de 1 a 5.');
  return score;
}

function requiredNumber(value, min, max, label) {
  const number = asNumber(value);
  if (number == null || number < min || number > max) throw new Error(`${label} tiene que estar entre ${min} y ${max}.`);
  return number;
}

function asNumber(value) {
  if (typeof value === 'number') return Number.isFinite(value) ? value : null;
  if (typeof value !== 'string' || !value.trim()) return null;
  const number = Number(value.trim().replace(',', '.'));
  return Number.isFinite(number) ? number : null;
}

function parseTime(value) {
  const parsed = typeof value === 'number' ? value : typeof value === 'string' ? Date.parse(value.trim()) : NaN;
  if (!Number.isSafeInteger(parsed) || parsed < 0 || parsed > 253402300799999) throw new Error('La fecha tiene que ser AAAA-MM-DD o una fecha ISO.');
  return parsed;
}

function fold(value) {
  return String(value ?? '').normalize('NFKD').replace(/\p{M}/gu, '').toLocaleLowerCase('es').trim();
}
