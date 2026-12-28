"use server";

import { refresh } from "next/cache";
import { act, type ActionState } from "@/lib/action";
import { unwrap } from "@/lib/api/client";
import { formReader } from "@/lib/form-data";

export async function closeMonth(companyId: string, period: string, _: ActionState, form: FormData): Promise<ActionState> {
  const result = await act(form, async (client) =>
    unwrap(await client.POST("/api/companies/{companyId}/tax-periods/{period}/close", { params: { path: { companyId, period } } })),
  );
  if (!result.ok) return result;
  refresh();
  return { ok: true };
}

export async function reopenMonth(companyId: string, period: string, _: ActionState, form: FormData): Promise<ActionState> {
  const reason = formReader(form).text("reason") ?? "";
  const result = await act(form, async (client) =>
    unwrap(await client.POST("/api/companies/{companyId}/tax-periods/{period}/reopen", { params: { path: { companyId, period } }, body: { reason } })),
  );
  if (!result.ok) return result;
  refresh();
  return { ok: true };
}
