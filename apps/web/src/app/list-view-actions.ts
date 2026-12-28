"use server";

import { cookies } from "next/headers";
import { LIST_VIEW_COOKIE, parseListView } from "@/lib/list-view";

const ONE_YEAR = 60 * 60 * 24 * 365;

/** Guarda a visão das listas neste navegador. Gravar o cookie já faz o Next montar a tela de novo. */
export async function saveListView(form: FormData) {
  const store = await cookies();
  store.set(LIST_VIEW_COOKIE, parseListView(form.get("view")), { maxAge: ONE_YEAR, sameSite: "lax", httpOnly: true });
}
