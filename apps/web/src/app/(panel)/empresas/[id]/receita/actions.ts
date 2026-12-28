"use server";

import { refresh } from "next/cache";
import { act, type ActionState } from "@/lib/action";
import { ensureOk, unwrap, type Schemas } from "@/lib/api/client";
import { monthLabel } from "@/lib/format";
import { formReader } from "@/lib/form-data";

export async function saveCredential(companyId: string, _: ActionState, form: FormData): Promise<ActionState> {
  const { text } = formReader(form);
  const body = { clientId: text("clientId") ?? "", clientSecret: text("clientSecret") ?? "" };
  // Sem chave de idempotência: ela guardaria a resposta de um pedido que leva um segredo.
  const result = await act(null, async (client) =>
    unwrap(await client.PUT("/api/companies/{companyId}/authority-credential", { params: { path: { companyId } }, body })),
  );
  if (!result.ok) return result;
  refresh();
  return { ok: true, message: "Credencial guardada. O primeiro extrato já foi pedido." };
}

export async function removeCredential(companyId: string): Promise<ActionState> {
  const result = await act(null, async (client) =>
    ensureOk(await client.DELETE("/api/companies/{companyId}/authority-credential", { params: { path: { companyId } } })),
  );
  if (!result.ok) return result;
  refresh();
  return { ok: true, message: "Credencial removida. A conferência diária parou." };
}

export async function requestStatement(companyId: string, kind: Exclude<Schemas["AuthorityRequestView"]["kind"], "PAYMENT_SLIP">, _: ActionState, form: FormData): Promise<ActionState> {
  const result = await act(form, async (client) =>
    unwrap(await client.POST("/api/companies/{companyId}/authority-requests", { params: { path: { companyId } }, body: { kind } })),
  );
  if (!result.ok) return result;
  refresh();
  return { ok: true };
}

export async function requestPaymentSlip(companyId: string, _: ActionState, form: FormData): Promise<ActionState> {
  const { text, decimal } = formReader(form);
  const period = text("period") ?? "";
  const result = await act(form, async (client) =>
    unwrap(
      await client.POST("/api/companies/{companyId}/authority-requests", {
        params: { path: { companyId } },
        body: { kind: "PAYMENT_SLIP", period, amount: decimal("amount") },
      }),
    ),
  );
  if (!result.ok) return result;
  refresh();
  return { ok: true, message: `DARF de ${monthLabel(period)} pedido. Ele aparece abaixo quando a Receita responder.` };
}
