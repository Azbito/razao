"use server";

import { refresh } from "next/cache";
import { redirect } from "next/navigation";
import { act, type ActionState } from "@/lib/action";
import { ensureOk, unwrap, type Schemas } from "@/lib/api/client";
import { formReader } from "@/lib/form-data";

function serviceData(form: FormData): Schemas["ServiceProfileData"] {
  const { text, decimal, digits } = formReader(form);
  return {
    name: text("name") ?? "",
    serviceListCode: digits("serviceListCode") ?? "",
    cityServiceCode: digits("cityServiceCode"),
    serviceCode: digits("serviceCode") ?? "",
    operationIndicator: digits("operationIndicator"),
    taxClassification: digits("taxClassification"),
    activityCode: text("activityCode"),
    issRate: decimal("issRate") ?? Number.NaN,
    description: text("description") ?? "",
  };
}

export async function saveService(id: string | null, _: ActionState, form: FormData): Promise<ActionState> {
  const body = serviceData(form);
  const result = await act(form, async (client) =>
    unwrap(id ? await client.PUT("/api/service-profiles/{id}", { params: { path: { id } }, body }) : await client.POST("/api/service-profiles", { body })),
  );
  if (!result.ok) return result;
  redirect("/servicos");
}

export async function removeService(id: string): Promise<ActionState> {
  const result = await act(null, async (client) => ensureOk(await client.DELETE("/api/service-profiles/{id}", { params: { path: { id } } })));
  if (!result.ok) return result;
  refresh();
  return { ok: true };
}
