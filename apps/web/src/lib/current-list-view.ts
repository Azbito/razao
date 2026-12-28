import "server-only";
import { cookies } from "next/headers";
import { LIST_VIEW_COOKIE, parseListView } from "./list-view";

/** A visão que a pessoa escolheu. Vem do cookie para a lista já chegar pronta, sem trocar de forma na tela. */
export async function currentListView() {
  return parseListView((await cookies()).get(LIST_VIEW_COOKIE)?.value);
}
