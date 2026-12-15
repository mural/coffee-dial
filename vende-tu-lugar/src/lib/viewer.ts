import { requireIdentity, type VerifiedIdentity } from "../../cursor/identity";

export type Viewer = {
  sub: string;
  name: string;
  stage: "production" | "preview";
  kind: "person" | "key";
};

export async function requireViewer(request: Request): Promise<Viewer | Response> {
  const identity = await requireIdentity(request);
  if (identity instanceof Response) return identity;
  return toViewer(identity);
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

export function json(data: unknown, status = 200): Response {
  return Response.json(data, {
    status,
    headers: { "cache-control": "private, no-store" },
  });
}

export function fail(message: string, status: number): Response {
  return json({ error: message }, status);
}
