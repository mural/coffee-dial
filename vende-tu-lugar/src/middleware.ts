import { NextResponse } from "next/server";
import type { NextRequest } from "next/server";

const GUEST_COOKIE = "vt_guest";

export async function middleware(request: NextRequest) {
  const guests = process.env.PUBLIC_GUESTS === "1" || request.headers.has("cf-ray");
  if (!guests) return NextResponse.next();

  const existing = request.cookies.get(GUEST_COOKIE)?.value;
  const guest = existing && /^[a-f0-9-]{36}$/.test(existing) ? existing : crypto.randomUUID();
  const headers = new Headers(request.headers);
  headers.set("x-vt-guest", guest);
  const response = NextResponse.next({ request: { headers } });
  if (guest !== existing) {
    response.cookies.set(GUEST_COOKIE, guest, {
      httpOnly: true,
      sameSite: "lax",
      secure: true,
      path: "/",
    });
  }
  return response;
}

export const config = {
  matcher: ["/((?!_next/static|_next/image|favicon.ico).*)"],
};
