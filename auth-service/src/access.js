// Coffee Dial sessions expire after 30 days without authenticated use.
import { validProof } from './core.js';

export const SESSION_TTL = 30 * 24 * 60 * 60 * 1000;
export async function createAccess(storage, user, now = Date.now(), scope = null, refreshId = null) {
  if (scope != null && scope !== 'mcp:read' && scope !== 'mcp:recipes' && scope !== 'mcp:shots') throw new Error('invalid');
  if (refreshId != null && !validProof(refreshId)) throw new Error('invalid');
  const expires = now + SESSION_TTL;
  const access = { user, expires };
  if (scope) access.scope = scope;
  if (refreshId) access.refreshId = refreshId;
  await storage.transaction(async tx => {
    await tx.put('access', access);
    await tx.setAlarm(expires);
  });
}
export async function readAccess(storage, now = Date.now()) {
  return storage.transaction(async tx => {
    const access = await tx.get('access');
    if (!access || access.expires <= now) return null;
    // Renew at most once per day; an expired credential never renews itself.
    if (access.expires - now < SESSION_TTL - 24 * 60 * 60 * 1000) {
      access.expires = now + SESSION_TTL;
      await tx.put('access', access);
      await tx.setAlarm(access.expires);
    }
    return access.scope ? { ...access.user, scope: access.scope } : access.user;
  });
}
