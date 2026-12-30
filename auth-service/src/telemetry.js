export const EVENT_NAMES = new Set([
  'app_open', 'home_viewed', 'shot_saved',
  'track_viewed', 'improve_viewed', 'account_viewed',
  'history_viewed', 'beans_viewed', 'analysis_viewed',
  'recipes_viewed', 'timer_viewed', 'shot_form_viewed',
  'shot_detail_viewed', 'assistant_viewed', 'tips_viewed',
  'backup_viewed',
  'shot_started', 'timer_started', 'recipe_saved'
]);
export const EVENT_VARIANTS = new Set(['A', 'B', 'C']);
export const CONFIG_VARIANTS = new Set(['A', 'B', 'C', 'split']);
export const DEFAULT_CONFIG = { homeBeanPhoto: false, usageVariant: null };

export function parseEvent(body) {
  if (!body || typeof body !== 'object' || Array.isArray(body)) return null;
  const keys = Object.keys(body);
  if (keys.length === 1 && keys[0] === 'name') {
    return EVENT_NAMES.has(body.name) ? { name: body.name, variant: null } : null;
  }
  if (keys.length === 2 && keys.includes('name') && keys.includes('variant')) {
    if (!EVENT_NAMES.has(body.name) || !EVENT_VARIANTS.has(body.variant)) return null;
    return { name: body.name, variant: body.variant };
  }
  return null;
}

export function parseConfigPatch(body) {
  if (!body || typeof body !== 'object' || Array.isArray(body)) return null;
  const keys = Object.keys(body);
  if (keys.length === 0) return null;
  if (keys.some(key => key !== 'homeBeanPhoto' && key !== 'usageVariant')) return null;
  const patch = {};
  if ('homeBeanPhoto' in body) {
    if (typeof body.homeBeanPhoto !== 'boolean') return null;
    patch.homeBeanPhoto = body.homeBeanPhoto;
  }
  if ('usageVariant' in body) {
    if (body.usageVariant !== null && !CONFIG_VARIANTS.has(body.usageVariant)) return null;
    patch.usageVariant = body.usageVariant;
  }
  return patch;
}

export function publicConfig(stored) {
  const variant = CONFIG_VARIANTS.has(stored?.usageVariant) ? stored.usageVariant : null;
  return { homeBeanPhoto: stored?.homeBeanPhoto === true, usageVariant: variant };
}
