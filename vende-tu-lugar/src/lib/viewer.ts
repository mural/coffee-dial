import { getIdentity, type VerifiedIdentity } from "../../cursor/identity";
import { guestsEnabled } from "./cloud";

export type Viewer = {
  sub: string;
  name: string;
  stage: "production" | "preview";
  kind: "person" | "key";
};

const GUEST_COOKIE = "vt_guest";

export async function requireViewer(request: Request): Promise<Viewer | Response> {
  const identity = await getIdentity(request);
  if (identity.verified && !identity.simulated) return toViewer(identity);
  if (await guestsEnabled()) {
    const guest = guestId(request);
    if (!guest) return fail("No se pudo abrir una sesión de prueba.", 401);
    return { sub: `guest:${guest}`, name: "Conductor", stage: "production", kind: "person" };
  }
  if (identity.verified) return toViewer(identity);
  return fail("Hace falta entrar para usar la app.", 401);
}

export function toViewer(identity: VerifiedIdentity): Viewer {
  const name = identity.name.trim() || (identity.kind === "key" ? "Clave" : "Conductor");
  return {
    sub: identity.sub,
    name,
    stage: identity.stage,
    kind: identity.kind,
  };
}

export function guestId(request: Request): string | null {
  const header = request.headers.get("x-vt-guest");
  if (header && /^[a-f0-9-]{36}$/.test(header)) return header;
  const cookie = request.headers.get("cookie") ?? "";
  const match = cookie.match(new RegExp(`(?:^|; )${GUEST_COOKIE}=([a-f0-9-]{36})`));
  return match?.[1] ?? null;
}

export function json(data: unknown, status = 200): Response {
  return Response.json(data, {
    status,
    headers: { "cache-control": "private, no-store" },
  });
}

export function fail(message: string, status: number): Response {
  return json({ error: message }, status);
}
