import { fail, json, requireViewer } from "@/lib/viewer";
import { arriveSpot, cancelSpot, completeSpot, paySpot, reserveSpot } from "@/lib/spots";

export const dynamic = "force-dynamic";

const ACTIONS = {
  reserve: reserveSpot,
  pay: paySpot,
  arrive: arriveSpot,
  complete: completeSpot,
  cancel: cancelSpot,
} as const;

export async function POST(request: Request, context: { params: Promise<{ id: string }> }) {
  const viewer = await requireViewer(request);
  if (viewer instanceof Response) return viewer;
  const { id } = await context.params;
  if (id.length < 8 || id.length > 80) return fail("Lugar inválido.", 400);
  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return fail("Falta la acción.", 400);
  }
  const action = body && typeof body === "object" ? (body as { action?: unknown }).action : undefined;
  if (typeof action !== "string" || !(action in ACTIONS)) return fail("Acción desconocida.", 400);
  const result = await ACTIONS[action as keyof typeof ACTIONS](id, viewer);
  if (typeof result === "string") return fail(result, 409);
  return json({ spot: result });
}
