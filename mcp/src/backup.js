export const FORMAT = "coffee-dial-backup";
export const MIN_SCHEMA = 1;
export const MAX_SCHEMA = 20;
export const MAX_BYTES = 10 * 1024 * 1024;
const DEFAULT_LIMIT = 5;
const MAX_LIMIT = 30;
const MAX_NOTE = 1000;

export function parseBackup(text) {
  if (typeof text !== "string" || byteLength(text) > MAX_BYTES) {
    throw new Error("La exportación supera el máximo de 10 MB.");
  }
  let root;
  try {
    root = JSON.parse(text, (key, value) => (key === "jpeg" ? undefined : value));
  } catch {
    throw new Error("La exportación no es JSON.");
  }
  if (!root || root.format !== FORMAT) {
    throw new Error("El archivo no es una exportación coffee-dial-backup.");
  }
  const schemaVersion = root.schemaVersion;
  if (!Number.isInteger(schemaVersion) || schemaVersion < MIN_SCHEMA || schemaVersion > MAX_SCHEMA) {
    throw new Error(`La exportación usa el esquema ${schemaVersion}, y este lector acepta 1 a ${MAX_SCHEMA}.`);
  }
  const beans = Array.isArray(root.beans) ? root.beans : [];
  const shots = Array.isArray(root.shots) ? root.shots : [];
  const recipes = Array.isArray(root.recipes) ? root.recipes : [];
  const byId = new Map(beans.filter((bean) => bean && bean.id).map((bean) => [bean.id, bean]));
  return {
    source: FORMAT,
    exportedAt: typeof root.exportedAt === "string" ? root.exportedAt : null,
    schemaVersion,
    revision: null,
    beans,
    shots,
    recipes,
    byId,
  };
}

export function parseSyncDocument(text) {
  if (typeof text !== "string" || byteLength(text) > MAX_BYTES) {
    throw new Error("La copia sincronizada supera el máximo de 10 MB.");
  }
  let root;
  try {
    root = JSON.parse(text, (key, value) => (key === "jpeg" ? undefined : value));
  } catch {
    throw new Error("La copia sincronizada no es JSON.");
  }
  const backup = root?.backup;
  if (!backup || backup.format !== FORMAT) {
    throw new Error("La respuesta de sync no trae un backup de Coffee Dial.");
  }
  if (typeof root.revision !== "number" || !Number.isFinite(root.revision)) {
    throw new Error("La respuesta de sync no trae revisión.");
  }
  const diary = parseBackup(JSON.stringify(backup));
  return { ...diary, source: "coffee-dial-sync", revision: root.revision };
}

export function listCoffees(diary, { includeArchived = false } = {}) {
  const counts = shotStats(diary);
  const coffees = diary.beans
    .filter((bean) => includeArchived || bean.archived !== true)
    .map((bean) => coffeeSummary(bean, counts.get(bean.id)))
    .sort((a, b) => (b.lastShotAt ?? "").localeCompare(a.lastShotAt ?? "") || a.name.localeCompare(b.name));
  return envelope(diary, { coffees });
}

export function brewHistory(diary, { coffee, since, until, limit } = {}) {
  const take = normalizeLimit(limit);
  const from = parseBound(since, false);
  const to = parseBound(until, true);
  if (from != null && to != null && from > to) {
    throw new Error("La fecha desde es posterior a la fecha hasta.");
  }
  const stats = shotStats(diary);
  const matched = matchCoffees(diary, coffee);
  const allowed = matched ? new Set(matched.map((bean) => bean.id)) : null;
  const shots = diary.shots
    .filter((shot) => shot && (allowed == null || allowed.has(shot.beanId)))
    .filter((shot) => {
      const at = shot.createdAt;
      return typeof at === "number" && (from == null || at >= from) && (to == null || at <= to);
    })
    .sort((a, b) => b.createdAt - a.createdAt || String(b.id).localeCompare(String(a.id)))
    .slice(0, take)
    .map((shot) => projectShot(diary, shot));
  return envelope(diary, {
    matchedCoffees: matched ? matched.map((bean) => coffeeSummary(bean, stats.get(bean.id))) : null,
    limit: take,
    shots,
  });
}

export function findRecipes(diary, { query } = {}) {
  const needle = fold(query ?? "");
  const recipes = diary.recipes
    .filter((recipe) => recipe && typeof recipe.name === "string")
    .filter((recipe) => {
      if (!needle) return true;
      return (
        fold(recipe.id) === needle ||
        fold(recipe.name).includes(needle) ||
        fold(recipe.beanName).includes(needle) ||
        fold(recipe.roaster).includes(needle)
      );
    })
    .slice(0, MAX_LIMIT)
    .map(projectRecipe);
  return envelope(diary, { recipes });
}

function envelope(diary, body) {
  return {
    source: diary.source,
    exportedAt: diary.exportedAt,
    schemaVersion: diary.schemaVersion,
    revision: diary.revision ?? null,
    ...body,
  };
}

function shotStats(diary) {
  const stats = new Map();
  for (const shot of diary.shots) {
    if (!shot || typeof shot.createdAt !== "number") continue;
    const current = stats.get(shot.beanId);
    if (!current) {
      stats.set(shot.beanId, { count: 1, last: shot.createdAt });
    } else {
      current.count += 1;
      if (shot.createdAt > current.last) current.last = shot.createdAt;
    }
  }
  return stats;
}

function coffeeSummary(bean, stats) {
  return {
    id: bean.id,
    name: bean.name ?? "",
    roaster: bean.roaster ?? "",
    origin: bean.origin ?? null,
    process: bean.process ?? null,
    archived: bean.archived === true,
    roastDate: millisToIso(bean.roastDate),
    shotCount: stats?.count ?? 0,
    lastShotAt: millisToIso(stats?.last),
  };
}

function matchCoffees(diary, coffee) {
  const needle = fold(coffee ?? "");
  if (!needle) return null;
  return diary.beans.filter((bean) => {
    if (fold(bean.id) === needle) return true;
    return [bean.name, bean.roaster, bean.origin, bean.process].some((part) => fold(part).includes(needle));
  });
}

function projectShot(diary, shot) {
  const bean = diary.byId.get(shot.beanId);
  const notes = typeof shot.notes === "string" ? shot.notes : "";
  return {
    id: shot.id,
    at: millisToIso(shot.createdAt),
    coffee: bean
      ? { id: bean.id, name: bean.name ?? "", roaster: bean.roaster ?? "", origin: bean.origin ?? null }
      : { id: shot.beanId, name: "", roaster: "", origin: null },
    dose: shot.dose,
    output: shot.output,
    ratio: ratio(shot.dose, shot.output),
    seconds: shot.seconds,
    grind: shot.grind ?? "",
    temperature: shot.temperature ?? null,
    firstDrop: shot.firstDrop ?? null,
    rating: shot.rating ?? null,
    notes: notes.length > MAX_NOTE ? notes.slice(0, MAX_NOTE) : notes,
    notesTruncated: notes.length > MAX_NOTE,
    tags: Array.isArray(shot.tags) ? shot.tags : [],
    taste: projectTaste(diary.schemaVersion, shot.taste),
    style: shot.style ?? null,
    milk: shot.milk ?? null,
    milkFoam: shot.milkFoam ?? null,
    extraWater: shot.extraWater ?? null,
    machine: shot.machine ?? null,
    grinder: shot.grinder ?? null,
    cup: shot.cup ?? null,
    dialIn: projectDialIn(shot.dialIn),
  };
}

function projectTaste(schemaVersion, taste) {
  if (!taste) return null;
  // Before backup 14 these scores are 0–10. The app maps them with floor((value + 1) / 2), and 0 becomes 1.
  const scale = (value) => {
    if (value == null) return null;
    if (schemaVersion >= 14) return value;
    return Math.max(1, Math.floor((value + 1) / 2));
  };
  return {
    impression: taste.impression ?? null,
    body: scale(taste.body),
    acidity: scale(taste.acidity),
    bitterness: scale(taste.bitterness),
  };
}

function projectDialIn(dialIn) {
  if (!dialIn) return null;
  return {
    roast: dialIn.roast ?? null,
    method: dialIn.method ?? null,
    goal: dialIn.goal ?? null,
    tasteBasis: dialIn.tasteBasis ?? null,
    favorite: dialIn.favorite === true,
  };
}

function projectRecipe(recipe) {
  return {
    id: recipe.id,
    name: recipe.name,
    beanName: recipe.beanName ?? "",
    roaster: recipe.roaster ?? "",
    dose: recipe.dose,
    output: recipe.output,
    ratio: ratio(recipe.dose, recipe.output),
    grind: recipe.grind ?? "",
    temperature: recipe.temperature ?? null,
    milk: recipe.milk ?? null,
    extraWater: recipe.extraWater ?? null,
    machine: recipe.machine ?? null,
    grinder: recipe.grinder ?? null,
    cup: recipe.cup ?? null,
    style: recipe.style ?? null,
    milkFoam: recipe.milkFoam ?? null,
  };
}

function ratio(dose, output) {
  if (typeof dose !== "number" || typeof output !== "number" || dose === 0) return null;
  return Math.round((output / dose) * 100) / 100;
}

function normalizeLimit(limit) {
  if (limit == null) return DEFAULT_LIMIT;
  if (!Number.isInteger(limit) || limit < 1 || limit > MAX_LIMIT) {
    throw new Error(`El límite tiene que ser un entero entre 1 y ${MAX_LIMIT}.`);
  }
  return limit;
}

function parseBound(value, endOfDay) {
  if (value == null || value === "") return null;
  if (typeof value !== "string") throw new Error("La fecha tiene que ser AAAA-MM-DD o una fecha ISO.");
  const dateOnly = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
  if (dateOnly) {
    const iso = endOfDay ? `${value}T23:59:59.999Z` : `${value}T00:00:00.000Z`;
    const parsed = Date.parse(iso);
    if (Number.isNaN(parsed)) throw new Error(`Fecha inválida: ${value}.`);
    return parsed;
  }
  const parsed = Date.parse(value);
  if (Number.isNaN(parsed)) throw new Error(`Fecha inválida: ${value}.`);
  return parsed;
}

function millisToIso(value) {
  if (typeof value !== "number" || !Number.isFinite(value)) return null;
  return new Date(value).toISOString();
}

function byteLength(text) {
  return new TextEncoder().encode(text).byteLength;
}

function fold(value) {
  return String(value ?? "")
    .normalize("NFKD")
    .replace(/\p{M}/gu, "")
    .toLocaleLowerCase("es")
    .trim();
}
