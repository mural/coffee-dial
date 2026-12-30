import { json, requireViewer } from "@/lib/viewer";
import { listMine } from "@/lib/spots";

export const dynamic = "force-dynamic";

export async function GET(request: Request) {
  const viewer = await requireViewer(request);
  if (viewer instanceof Response) return viewer;
  return json({ spots: await listMine(viewer), viewer: { name: viewer.name } });
}
