"use server";

import { redirect } from "next/navigation";
import { auth, keycloakEndpoint, signIn, signOut } from "@/auth";
import { safePath } from "@/lib/return-to";

export async function signInWithKeycloak(form: FormData) {
  await signIn("keycloak", { redirectTo: safePath(form.get("returnTo")) });
}

/** Sai do app e do Keycloak (senão o próximo login entra direto pela sessão SSO). */
export async function signOutEverywhere() {
  const session = await auth();
  await signOut({ redirect: false });
  const url = new URL(keycloakEndpoint("logout"));
  // Com o id_token o Keycloak encerra na hora; sem ele, pararia numa página de confirmação.
  if (session?.idToken) url.searchParams.set("id_token_hint", session.idToken);
  else url.searchParams.set("client_id", process.env.AUTH_KEYCLOAK_ID ?? "");
  url.searchParams.set("post_logout_redirect_uri", `${process.env.AUTH_URL ?? "http://localhost:3000"}/login`);
  redirect(url.toString());
}
