"use server";

import { refresh } from "next/cache";
import { act, type ActionState } from "@/lib/action";
import { unwrap } from "@/lib/api/client";
import { formReader } from "@/lib/form-data";

export async function cancelDocument(documentId: string, _: ActionState, form: FormData): Promise<ActionState> {
  const reason = formReader(form).text("reason") ?? "";
  const result = await act(form, async (client) =>
    unwrap(await client.POST("/api/documents/{id}/cancellation", { params: { path: { id: documentId } }, body: { reason } })),
  );
  if (!result.ok) return result;
  refresh();
  return { ok: true };
}

export async function undoCredit(documentId: string): Promise<ActionState> {
  const result = await act(null, async (client) => unwrap(await client.DELETE("/api/documents/{id}/credit-confirmation", { params: { path: { id: documentId } } })));
  if (!result.ok) return result;
  refresh();
  return { ok: true, message: "Confirmação desfeita. O crédito voltou para a lista de espera." };
}
