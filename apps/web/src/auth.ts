import NextAuth from "next-auth";
import Keycloak from "next-auth/providers/keycloak";

/**
 * Login no Keycloak (realm "razao", client confidencial "razao-web").
 *
 * O app é um BFF: o navegador nunca fala com a API Java. O access token fica no cookie
 * criptografado do Auth.js e só é lido no servidor (Server Components, Server Actions e
 * Route Handlers). A rota /api/auth/session devolve a sessão sem os tokens (ver route.ts).
 */

const RENOVAR_ANTES_MS = 60_000;

type TokenKeycloak = {
  accessToken?: string;
  refreshToken?: string;
  expiraEm?: number;
  papeis?: string[];
  escritorioId?: string;
  erro?: "RenovacaoFalhou";
};

function decodificar(jwt: string): Record<string, unknown> {
  return JSON.parse(Buffer.from(jwt.split(".")[1], "base64url").toString("utf8"));
}

function dadosDoAccessToken(accessToken: string) {
  const claims = decodificar(accessToken);
  const realm = claims.realm_access as { roles?: string[] } | undefined;
  return {
    papeis: (realm?.roles ?? []).filter((p) => p === "CONTADOR" || p === "AUDITOR"),
    escritorioId: claims.escritorio_id as string | undefined,
  };
}

async function renovar(token: TokenKeycloak): Promise<TokenKeycloak> {
  try {
    const resposta = await fetch(`${process.env.AUTH_KEYCLOAK_ISSUER}/protocol/openid-connect/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "refresh_token",
        client_id: process.env.AUTH_KEYCLOAK_ID!,
        client_secret: process.env.AUTH_KEYCLOAK_SECRET!,
        refresh_token: token.refreshToken!,
      }),
    });
    const novo = await resposta.json();
    if (!resposta.ok) throw novo;
    return {
      ...token,
      accessToken: novo.access_token,
      refreshToken: novo.refresh_token ?? token.refreshToken,
      expiraEm: Date.now() + novo.expires_in * 1000,
      ...dadosDoAccessToken(novo.access_token),
      erro: undefined,
    };
  } catch {
    return { ...token, erro: "RenovacaoFalhou" };
  }
}

export const { handlers, auth, signIn, signOut } = NextAuth({
  providers: [Keycloak],
  pages: { signIn: "/login" },
  session: { strategy: "jwt" },
  callbacks: {
    async jwt({ token, account }) {
      const t = token as typeof token & TokenKeycloak;
      if (account?.access_token) {
        return {
          ...t,
          accessToken: account.access_token,
          refreshToken: account.refresh_token,
          expiraEm: (account.expires_at ?? 0) * 1000,
          ...dadosDoAccessToken(account.access_token),
        };
      }
      if (t.expiraEm && Date.now() < t.expiraEm - RENOVAR_ANTES_MS) {
        return t;
      }
      return t.refreshToken ? renovar(t) : { ...t, erro: "RenovacaoFalhou" as const };
    },
    async session({ session, token }) {
      const t = token as typeof token & TokenKeycloak;
      return {
        ...session,
        accessToken: t.accessToken,
        papeis: t.papeis ?? [],
        escritorioId: t.escritorioId,
        erro: t.erro,
      };
    },
    authorized({ auth }) {
      return !!auth?.user && !(auth as { erro?: string }).erro;
    },
  },
});

declare module "next-auth" {
  interface Session {
    /** Só no servidor: removido da resposta de /api/auth/session. */
    accessToken?: string;
    papeis: string[];
    escritorioId?: string;
    erro?: "RenovacaoFalhou";
  }
}
