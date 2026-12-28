"use server";

import { refresh } from "next/cache";
import { act, type ActionState } from "@/lib/action";
import { unwrap } from "@/lib/api/client";
import { count, money, monthLabel } from "@/lib/format";
import { formReader } from "@/lib/form-data";

export async function confirmCredits(companyId: string, _: ActionState, form: FormData): Promise<ActionState> {
  const period = formReader(form).text("period") ?? "";
  const documentIds = form.getAll("documentIds").filter((id) => typeof id === "string");
  const result = await act(form, async (client) =>
    unwrap(await client.POST("/api/companies/{companyId}/credit-confirmations", { params: { path: { companyId } }, body: { period, documentIds } })),
  );
  if (!result.ok) return result;
  refresh();
  const total = result.value.reduce((sum, { credit }) => sum + credit.cbs + credit.ibs, 0);
  return { ok: true, message: `Crédito de ${money(total)} em ${count(result.value.length, "nota", "notas")} entrou na apuração de ${monthLabel(period)}.` };
}
