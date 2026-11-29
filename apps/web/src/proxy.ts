import { NextResponse } from "next/server";
import { auth } from "@/auth";

/**
 * Checagem otimista: sem sessão, manda para o login. A autorização de verdade é da API
 * (papéis do Keycloak e RLS por escritório no PostgreSQL).
 */
export default auth((request) => {
  if (!request.auth?.user || request.auth.erro) {
    const login = new URL("/login", request.nextUrl);
    login.searchParams.set("voltar", request.nextUrl.pathname + request.nextUrl.search);
    return NextResponse.redirect(login);
  }
});

export const config = {
  matcher: ["/((?!api/auth|login|_next/static|_next/image|favicon.ico).*)"],
};
