import { fail, json, requireViewer } from "@/lib/viewer";
import { listOpen, parsePublish, publishSpot } from "@/lib/spots";

export const dynamic = "force-dynamic";

export async function GET(request: Request) {
  const viewer = await requireViewer(request);
  if (viewer instanceof Response) return viewer;
  return json({ spots: await listOpen(viewer) });
}

export async function POST(request: Request) {
  const viewer = await requireViewer(request);
  if (viewer instanceof Response) return viewer;
  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return fail("No se pudo leer el aviso.", 400);
  }
  const parsed = parsePublish(body);
  if (!parsed.ok) return fail(parsed.error, 400);
  const created = await publishSpot(viewer, parsed.data);
  if (typeof created === "string") return fail(created, 409);
  return json({ spot: created }, 201);
}
