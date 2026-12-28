"use server";

import { refresh } from "next/cache";
import { act, type ActionState } from "@/lib/action";
import { unwrap } from "@/lib/api/client";
import { formReader, oneOf } from "@/lib/form-data";

export async function cancelServiceInvoice(invoiceId: string, _: ActionState, form: FormData): Promise<ActionState> {
  const { text } = formReader(form);
  const body = { cause: oneOf(["NOT_PROVIDED", "ISSUING_ERROR", "OTHER"], text("cause"), "OTHER"), reason: text("reason") ?? "" };
  const result = await act(form, async (client) =>
    unwrap(await client.POST("/api/service-invoices/{id}/cancellation", { params: { path: { id: invoiceId } }, body })),
  );
  if (!result.ok) return result;
  refresh();
  return { ok: true };
}
