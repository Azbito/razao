import type { NextRequest } from "next/server";
import { handlers } from "@/auth";

export const { POST } = handlers;

/** O navegador não precisa do access token: /api/auth/session sai sem ele. */
export async function GET(request: NextRequest) {
  const resposta = await handlers.GET(request);
  if (!request.nextUrl.pathname.endsWith("/session")) {
    return resposta;
  }
  const sessao = await resposta.json();
  if (sessao) {
    delete sessao.accessToken;
  }
  return Response.json(sessao, { status: resposta.status, headers: resposta.headers });
}
