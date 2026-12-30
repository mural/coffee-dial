export const EVENT_NAMES = new Set(['app_open', 'shot_saved', 'home_viewed']);
export const DEFAULT_CONFIG = { homeBeanPhoto: false };

export function parseEvent(body) {
  if (!body || typeof body !== 'object' || Array.isArray(body)) return null;
  const keys = Object.keys(body);
  if (keys.length !== 1 || keys[0] !== 'name') return null;
  return EVENT_NAMES.has(body.name) ? body.name : null;
}

export function parseConfigPatch(body) {
  if (!body || typeof body !== 'object' || Array.isArray(body)) return null;
  const keys = Object.keys(body);
  if (keys.length !== 1 || keys[0] !== 'homeBeanPhoto' || typeof body.homeBeanPhoto !== 'boolean') return null;
  return { homeBeanPhoto: body.homeBeanPhoto };
}

export function publicConfig(stored) {
  return { homeBeanPhoto: stored?.homeBeanPhoto === true };
}
