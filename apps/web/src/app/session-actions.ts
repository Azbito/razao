"use server";

import { redirect } from "next/navigation";
import { signIn, signOut } from "@/auth";

export async function entrar(formData: FormData) {
  const voltar = String(formData.get("voltar") ?? "/");
  await signIn("keycloak", { redirectTo: voltar.startsWith("/") ? voltar : "/" });
}

/** Sai do app e do Keycloak (senão o próximo login entra direto pela sessão SSO). */
export async function sair() {
  await signOut({ redirect: false });
  const url = new URL(`${process.env.AUTH_KEYCLOAK_ISSUER}/protocol/openid-connect/logout`);
  url.searchParams.set("client_id", process.env.AUTH_KEYCLOAK_ID!);
  url.searchParams.set("post_logout_redirect_uri", `${process.env.AUTH_URL ?? "http://localhost:3000"}/login`);
  redirect(url.toString());
}
