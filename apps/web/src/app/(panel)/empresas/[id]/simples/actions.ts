"use server";

import { refresh } from "next/cache";
import { act, type ActionState } from "@/lib/action";
import { unwrap } from "@/lib/api/client";
import { formReader } from "@/lib/form-data";

export async function saveRates(companyId: string, period: string, _: ActionState, form: FormData): Promise<ActionState> {
  const { text, decimal, lines } = formReader(form);
  const rates = lines("rates").map((i) => ({
    activityCode: text(`rates.${i}.activityCode`) ?? "",
    totalRate: decimal(`rates.${i}.totalRate`) ?? Number.NaN,
    cbsRate: decimal(`rates.${i}.cbsRate`) ?? Number.NaN,
    ibsRate: decimal(`rates.${i}.ibsRate`) ?? Number.NaN,
  }));
  const repeated = rates.findIndex((rate, i) => rates.findIndex((other) => other.activityCode === rate.activityCode) !== i);
  if (repeated >= 0) {
    // A API ficaria só com a última linha, sem avisar.
    return { ok: false, message: "A mesma atividade aparece duas vezes. Deixe uma linha para cada.", fields: { [`rates[${repeated}].activityCode`]: "Atividade repetida" } };
  }
  const result = await act(form, async (client) =>
    unwrap(await client.PUT("/api/companies/{companyId}/simplified-rates/{period}", { params: { path: { companyId, period } }, body: { rates } })),
  );
  if (!result.ok) return result;
  refresh();
  return { ok: true, message: "Alíquotas salvas. Valem para as próximas notas do mês; as já registradas não mudam." };
}
