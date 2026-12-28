import NextAuth from "next-auth";
import Keycloak from "next-auth/providers/keycloak";

/**
 * Login no Keycloak (realm "razao", client confidencial "razao-web").
 *
 * O app é um BFF: o navegador nunca fala com a API Java. Os tokens ficam no cookie criptografado
 * do Auth.js e só são lidos no servidor (Server Components, Server Actions e Route Handlers).
 * A rota /api/auth/session devolve a sessão sem eles (ver route.ts).
 */

const REFRESH_BEFORE_MS = 60_000;

const issuer = process.env.AUTH_KEYCLOAK_ISSUER ?? "";
/** Dentro do Docker ou do Kubernetes o endereço público do Keycloak pode não ser alcançável. */
const internalUrl = process.env.AUTH_KEYCLOAK_INTERNAL_URL || issuer;

export const keycloakEndpoint = (name: string, base = issuer) => `${base}/protocol/openid-connect/${name}`;

const text = (value: unknown) => (typeof value === "string" ? value : undefined);
const isRecord = (value: unknown): value is Record<string, unknown> => typeof value === "object" && value !== null;

/** Só lê: quem confere a assinatura do token é a API. */
function claimsOf(jwt: string): { tenantId?: string } {
  const claims: unknown = JSON.parse(Buffer.from(jwt.split(".")[1] ?? "", "base64url").toString("utf8"));
  return { tenantId: isRecord(claims) ? text(claims.tenant_id) : undefined };
}

type Renewed = { access_token: string; refresh_token?: string; id_token?: string; expires_in: number };

const isRenewed = (value: unknown): value is Renewed =>
  isRecord(value) && typeof value.access_token === "string" && typeof value.expires_in === "number";

async function renew(refreshToken: string): Promise<Renewed | null> {
  try {
    const response = await fetch(keycloakEndpoint("token", internalUrl), {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "refresh_token",
        client_id: process.env.AUTH_KEYCLOAK_ID ?? "",
        client_secret: process.env.AUTH_KEYCLOAK_SECRET ?? "",
        refresh_token: refreshToken,
      }),
    });
    const body: unknown = await response.json();
    return response.ok && isRenewed(body) ? body : null;
  } catch {
    return null;
  }
}

export const { handlers, auth, signIn, signOut } = NextAuth({
  providers: [
    Keycloak({
      issuer,
      authorization: { url: keycloakEndpoint("auth"), params: { scope: "openid profile email" } },
      token: keycloakEndpoint("token", internalUrl),
      userinfo: keycloakEndpoint("userinfo", internalUrl),
      jwks_endpoint: keycloakEndpoint("certs", internalUrl),
    }),
  ],
  // Erros do Auth.js (Keycloak fora do ar, configuração) voltam para a nossa tela de login.
  pages: { signIn: "/login", error: "/login" },
  session: { strategy: "jwt" },
  callbacks: {
    async jwt({ token, account }) {
      if (account?.access_token) {
        return {
          ...token,
          accessToken: account.access_token,
          refreshToken: account.refresh_token,
          idToken: account.id_token,
          expiresAt: (account.expires_at ?? 0) * 1000,
          ...claimsOf(account.access_token),
          error: undefined,
        };
      }
      // Em milissegundos. O Auth.js entrega o conteúdo do cookie sem tipo.
      if (typeof token.expiresAt === "number" && Date.now() < token.expiresAt - REFRESH_BEFORE_MS) return token;

      const refreshToken = text(token.refreshToken);
      const renewed = refreshToken ? await renew(refreshToken) : null;
      if (!renewed) return { ...token, error: "RefreshFailed" as const };
      return {
        ...token,
        accessToken: renewed.access_token,
        refreshToken: renewed.refresh_token ?? refreshToken,
        idToken: renewed.id_token ?? token.idToken,
        expiresAt: Date.now() + renewed.expires_in * 1000,
        ...claimsOf(renewed.access_token),
        error: undefined,
      };
    },
    async session({ session, token }) {
      return {
        ...session,
        accessToken: text(token.accessToken),
        idToken: text(token.idToken),
        tenantId: text(token.tenantId),
        error: token.error === "RefreshFailed" ? ("RefreshFailed" as const) : undefined,
      };
    },
  },
});

declare module "next-auth" {
  interface Session {
    /** Só no servidor: removidos da resposta de /api/auth/session. */
    accessToken?: string;
    idToken?: string;
    tenantId?: string;
    error?: "RefreshFailed";
  }
}
