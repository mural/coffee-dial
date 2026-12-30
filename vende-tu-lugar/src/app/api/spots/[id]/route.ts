import { fail, json, requireViewer } from "@/lib/viewer";
import { getSpot } from "@/lib/spots";

export const dynamic = "force-dynamic";

export async function GET(request: Request, context: { params: Promise<{ id: string }> }) {
  const viewer = await requireViewer(request);
  if (viewer instanceof Response) return viewer;
  const { id } = await context.params;
  if (!/^[a-zA-Z0-9-]{8,80}$/.test(id)) return fail("Lugar inválido.", 400);
  const spot = await getSpot(id, viewer);
  if (!spot) return fail("Ese lugar ya no está.", 404);
  return json({ spot });
}
