"use server";

import { refresh } from "next/cache";
import { act, type ActionState } from "@/lib/action";
import { unwrap } from "@/lib/api/client";
import { formReader } from "@/lib/form-data";

export async function cancelInvoice(invoiceId: string, _: ActionState, form: FormData): Promise<ActionState> {
  const reason = formReader(form).text("reason") ?? "";
  const result = await act(form, async (client) =>
    unwrap(await client.POST("/api/invoices/{id}/cancellation", { params: { path: { id: invoiceId } }, body: { reason } })),
  );
  if (!result.ok) return result;
  refresh();
  return { ok: true };
}

export async function correctInvoice(invoiceId: string, _: ActionState, form: FormData): Promise<ActionState> {
  const text = formReader(form).text("text") ?? "";
  const result = await act(form, async (client) =>
    unwrap(await client.POST("/api/invoices/{id}/corrections", { params: { path: { id: invoiceId } }, body: { text } })),
  );
  if (!result.ok) return result;
  refresh();
  return { ok: true };
}
