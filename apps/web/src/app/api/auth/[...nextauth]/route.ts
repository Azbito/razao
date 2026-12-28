import type { NextRequest } from "next/server";
import { auth, handlers } from "@/auth";

export const { POST } = handlers;

/** O navegador não precisa dos tokens: /api/auth/session devolve só o nome, o papel e a validade. */
export async function GET(request: NextRequest) {
  if (!request.nextUrl.pathname.endsWith("/session")) return handlers.GET(request);
  const session = await auth();
  const body = session ? { user: session.user, expires: session.expires, error: session.error } : null;
  return Response.json(body, { headers: { "Cache-Control": "private, no-store" } });
}
