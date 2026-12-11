import { createRemoteJWKSet, jwtVerify } from 'jose';

export const TTL = 5 * 60_000;
export const validProof = value => typeof value === 'string' && /^[A-Za-z0-9_-]{43}$/.test(value);
export const random = () => b64(crypto.getRandomValues(new Uint8Array(32)));
const b64 = bytes => btoa(String.fromCharCode(...bytes)).replaceAll('+', '-').replaceAll('/', '_').replaceAll('=', '');
export const hash = async value => b64(new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(value))));
export class AuthError extends Error {}
const googleKeys = createRemoteJWKSet(new URL('https://www.googleapis.com/oauth2/v3/certs'));
const appleKeys = createRemoteJWKSet(new URL('https://appleid.apple.com/auth/keys'));

export async function verifyGoogle(token, env, nonce, keys = googleKeys) {
  const { payload } = await jwtVerify(token, keys, {
    issuer: ['https://accounts.google.com', 'accounts.google.com'], audience: env.GOOGLE_CLIENT_ID,
    algorithms: ['RS256'], requiredClaims: ['exp', 'iat', 'sub', 'nonce'], maxTokenAge: '10m', clockTolerance: 10,
  });
  if (payload.nonce !== nonce || !payload.sub || payload.email_verified !== true || typeof payload.email !== 'string') throw new AuthError('identity');
  const allowed = env.ALLOWED_EMAILS.split(',').map(s => s.trim().toLowerCase());
  if (!allowed.includes(payload.email.toLowerCase())) throw new AuthError('not_allowed');
  return { id: payload.sub, email: payload.email, displayName: typeof payload.name === 'string' ? payload.name : null, provider: 'google' };
}

export async function verifySyncGoogle(token, env, keys = googleKeys) {
  const audience = [env.GOOGLE_CLIENT_ID, env.GOOGLE_IOS_CLIENT_ID].filter(Boolean);
  const { payload } = await jwtVerify(token, keys, { issuer: ['https://accounts.google.com', 'accounts.google.com'], audience,
    algorithms: ['RS256'], requiredClaims: ['exp', 'iat', 'sub'], maxTokenAge: '70m', clockTolerance: 10 });
  if (typeof payload.sub !== 'string' || !payload.sub || payload.email_verified !== true || typeof payload.email !== 'string') throw new AuthError('identity');
  if (!env.ALLOWED_EMAILS.split(',').map(s => s.trim().toLowerCase()).includes(payload.email.toLowerCase())) throw new AuthError('not_allowed');
  return { id: payload.sub, email: payload.email, displayName: typeof payload.name === 'string' ? payload.name : null, provider: 'google' };
}

export async function verifySyncApple(token, env, keys = appleKeys) {
  const audience = [env.APPLE_CLIENT_ID, env.APPLE_BUNDLE_ID, 'com.coffeedial.app', 'mural.coffee-dial'].filter(Boolean);
  const { payload } = await jwtVerify(token, keys, {
    issuer: 'https://appleid.apple.com',
    audience: audience.length > 0 ? audience : undefined,
    algorithms: ['RS256'], requiredClaims: ['exp', 'iat', 'sub'], maxTokenAge: '180m', clockTolerance: 10
  });
  if (typeof payload.sub !== 'string' || !payload.sub || typeof payload.email !== 'string') throw new AuthError('identity');
  const emailVerified = payload.email_verified === true || payload.email_verified === 'true';
  if (!emailVerified) throw new AuthError('identity');
  if (!env.ALLOWED_EMAILS.split(',').map(s => s.trim().toLowerCase()).includes(payload.email.toLowerCase())) throw new AuthError('not_allowed');
  return { id: payload.sub, email: payload.email, displayName: null, provider: 'apple' };
}

export async function verifySyncToken(token, env, gKeys = googleKeys, aKeys = appleKeys) {
  try {
    const parts = token.split('.');
    if (parts.length === 3) {
      const payloadStr = atob(parts[1].replace(/-/g, '+').replace(/_/g, '/'));
      const payload = JSON.parse(payloadStr);
      if (payload.iss === 'https://appleid.apple.com') {
        return await verifySyncApple(token, env, aKeys);
      }
    }
  } catch (err) {
    if (err instanceof AuthError) throw err;
  }
  return await verifySyncGoogle(token, env, gKeys);
}

export async function googleExchange(code, record, env) {
  const response = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ code, client_id: env.GOOGLE_CLIENT_ID, client_secret: env.GOOGLE_CLIENT_SECRET,
      redirect_uri: `${env.PUBLIC_ORIGIN}/google/callback`, grant_type: 'authorization_code', code_verifier: record.googleVerifier }),
    signal: AbortSignal.timeout(15_000),
  });
  if (!response.ok) throw new AuthError('provider');
  const body = await response.json();
  if (typeof body.id_token !== 'string') throw new AuthError('provider');
  return verifyGoogle(body.id_token, env, record.nonce);
}

// Each instance owns one short-lived attempt or user sync state. Storage transactions serialize checks.
export class Session {
  constructor(storage, env, exchange = googleExchange, now = () => Date.now()) {
    this.storage = storage; this.env = env; this.exchange = exchange; this.now = now;
  }
  async init(input) {
    if (!validProof(input.challenge) || !validProof(input.appState) || !validProof(input.browserHash)) throw new AuthError('invalid');
    let oauth = null;
    if (input.oauth != null) {
      const source = input.oauth;
      if (input.platform !== 'mcp' || !source || typeof source.redirectUri !== 'string' || source.redirectUri.length > 500 ||
          !validProof(source.codeChallenge) || !validProof(source.clientId) || typeof source.resource !== 'string' || source.resource.length > 300 ||
          (source.state != null && (typeof source.state !== 'string' || source.state.length > 512)) ||
          (source.scope != null && source.scope !== 'mcp:read' && source.scope !== 'mcp:recipes' && source.scope !== 'mcp:shots')) throw new AuthError('invalid');
      oauth = { clientId: source.clientId, redirectUri: source.redirectUri, codeChallenge: source.codeChallenge, state: source.state ?? null, resource: source.resource, scope: source.scope || 'mcp:shots' };
    }
    const record = { challenge: input.challenge, appState: input.appState, browserHash: input.browserHash, platform: input.platform, returnTo: input.returnTo, ...(oauth ? { oauth } : {}), expires: this.now() + TTL, status: 'pending', nonce: random(), googleVerifier: random() };
    await this.storage.transaction(async tx => {
      if (await tx.get('session')) throw new AuthError('duplicate');
      await tx.put('session', record);
      await tx.setAlarm(record.expires);
    });
    return { nonce: record.nonce, googleChallenge: await hash(record.googleVerifier) };
  }
  async callback(input) {
    const record = await this.storage.transaction(async tx => {
      const r = await tx.get('session');
      if (!r || r.expires < this.now() || r.status !== 'pending' || r.browserHash !== input.browserHash) throw new AuthError('invalid');
      await tx.put('session', { ...r, status: 'verifying' });
      return r;
    });
    const oauth = record.oauth ? { ...record.oauth } : null;
    if (input.error) { await this.storage.deleteAll(); return { appState: record.appState, platform: record.platform, returnTo: record.returnTo, error: 'cancelled', ...(oauth ? { oauth } : {}) }; }
    try {
      if (typeof input.code !== 'string' || input.code.length > 4096) throw new AuthError('code');
      const user = await this.exchange(input.code, record, this.env);
      const ticket = random();
      await this.storage.put('session', { appState: record.appState, challenge: record.challenge,
        status: 'ready', ticketHash: await hash(ticket), expires: Math.min(record.expires, this.now() + 60_000), user });
      return { appState: record.appState, platform: record.platform, returnTo: record.returnTo, ticket, ...(oauth ? { oauth: { ...oauth, user } } : {}) };
    } catch { await this.storage.deleteAll(); return { appState: record.appState, platform: record.platform, returnTo: record.returnTo, error: 'failed', ...(oauth ? { oauth } : {}) }; }
  }
  async pending(input) {
    const record = await this.storage.get('session');
    if (!record || record.expires < this.now() || record.status !== 'pending' || record.browserHash !== input.browserHash || !record.oauth) throw new AuthError('invalid');
    return { nonce: record.nonce, googleChallenge: await hash(record.googleVerifier) };
  }
  async consume(input) {
    if (!validProof(input.verifier) || !validProof(input.ticket) || !validProof(input.appState)) throw new AuthError('invalid');
    const challenge = await hash(input.verifier), ticketHash = await hash(input.ticket);
    return this.storage.transaction(async tx => {
      const r = await tx.get('session');
      if (!r || r.status !== 'ready' || r.expires < this.now() || r.challenge !== challenge ||
          r.ticketHash !== ticketHash || r.appState !== input.appState) throw new AuthError('invalid');
      await tx.delete('session');
      await tx.deleteAlarm();
      return r.user;
    });
  }
}
