"use server";

import { redirect } from "next/navigation";
import { refresh } from "next/cache";
import { act, type ActionState } from "@/lib/action";
import { unwrap } from "@/lib/api/client";
import { formatDate } from "@/lib/format";
import { formReader, oneOf } from "@/lib/form-data";

export async function postEntry(companyId: string, _: ActionState, form: FormData): Promise<ActionState> {
  const { text, decimal, lines } = formReader(form);
  const result = await act(form, async (client) =>
    unwrap(
      await client.POST("/api/companies/{companyId}/journal-entries", {
        params: { path: { companyId } },
        body: {
          postedOn: text("postedOn") ?? "",
          memo: text("memo") ?? "",
          lines: lines("lines").map((i) => ({
            account: text(`lines.${i}.account`) ?? "",
            side: oneOf(["D", "C"], text(`lines.${i}.side`), "D"),
            amount: decimal(`lines.${i}.amount`) ?? Number.NaN,
          })),
        },
      }),
    ),
  );
  if (!result.ok) return result;
  redirect(`/empresas/${companyId}/lancamentos?period=${result.value.postedOn.slice(0, 7)}&registered=1`);
}

export async function reverseEntry(entryId: string, _: ActionState, form: FormData): Promise<ActionState> {
  const { text } = formReader(form);
  const result = await act(form, async (client) =>
    unwrap(
      await client.POST("/api/journal-entries/{id}/reversal", {
        params: { path: { id: entryId } },
        body: { postedOn: text("postedOn") ?? "", reason: text("reason") ?? "" },
      }),
    ),
  );
  if (!result.ok) return result;
  refresh();
  return { ok: true, message: `Estorno lançado em ${formatDate(result.value.postedOn)}.` };
}
