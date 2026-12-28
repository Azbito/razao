import { NextResponse } from "next/server";
import { auth } from "@/auth";
import { contentSecurityPolicy } from "@/lib/security-headers";

const issuer = process.env.AUTH_KEYCLOAK_ISSUER;
const policy = contentSecurityPolicy({
  development: process.env.NODE_ENV === "development",
  signInOrigin: issuer ? new URL(issuer).origin : "",
});

/**
 * Checagem otimista: sem sessão, manda para o login. A autorização de verdade é da API
 * (papéis do Keycloak e RLS por escritório no PostgreSQL).
 */
export default auth((request) => {
  const signedIn = request.auth?.user && !request.auth.error;
  // Um envio de formulário não é redirecionado: a action responde "sessão acabou" e o texto não se perde.
  const open = request.nextUrl.pathname === "/login" || request.headers.has("next-action");
  if (!signedIn && !open) {
    const login = new URL("/login", request.nextUrl);
    login.searchParams.set("returnTo", request.nextUrl.pathname + request.nextUrl.search);
    return NextResponse.redirect(login);
  }
  const response = NextResponse.next();
  response.headers.set("Content-Security-Policy", policy);
  return response;
});

export const config = {
  matcher: ["/((?!api/auth|healthz|_next/static|_next/image|favicon.ico).*)"],
};
