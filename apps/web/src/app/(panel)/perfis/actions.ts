"use server";

import { redirect } from "next/navigation";
import { refresh } from "next/cache";
import { act, type ActionState } from "@/lib/action";
import { ensureOk, unwrap, type Schemas } from "@/lib/api/client";
import { formReader } from "@/lib/form-data";

function profileData(form: FormData): Schemas["InvoiceProfileData"] {
  const { text, decimal, checked } = formReader(form);
  return {
    name: text("name") ?? "",
    officeDefault: checked("officeDefault"),
    operationDescription: text("operationDescription") ?? "",
    inStateOperationCode: text("inStateOperationCode") ?? "",
    interstateOperationCode: text("interstateOperationCode") ?? "",
    purpose: decimal("purpose"),
    goodsOrigin: decimal("goodsOrigin"),
    finalConsumer: checked("finalConsumer"),
    buyerPresence: text("buyerPresence"),
    freightMode: text("freightMode"),
    paymentMethod: text("paymentMethod"),
    defaultUnit: text("defaultUnit"),
    activityCode: text("activityCode"),
    icms: {
      taxSituation: text("icmsSituation") ?? "",
      inStateRate: decimal("icmsInStateRate"),
      interstateRate: decimal("icmsInterstateRate"),
      baseReduction: decimal("icmsBaseReduction"),
      benefitCode: text("icmsBenefitCode")?.toUpperCase(),
      creditRate: decimal("icmsCreditRate"),
    },
    pis: { taxSituation: text("pisSituation") ?? "", rate: decimal("pisRate") },
    cofins: { taxSituation: text("cofinsSituation") ?? "", rate: decimal("cofinsRate") },
    ibsCbs: { taxSituation: text("ibsCbsSituation") ?? "000", taxClassification: text("taxClassification") ?? "000001" },
    additionalInformation: text("additionalInformation"),
  };
}

export async function saveProfile(id: string | null, _: ActionState, form: FormData): Promise<ActionState> {
  const body = profileData(form);
  const result = await act(form, async (client) =>
    unwrap(id ? await client.PUT("/api/invoice-profiles/{id}", { params: { path: { id } }, body }) : await client.POST("/api/invoice-profiles", { body })),
  );
  if (!result.ok) return result;
  redirect("/perfis");
}

export async function removeProfile(id: string): Promise<ActionState> {
  const result = await act(null, async (client) => ensureOk(await client.DELETE("/api/invoice-profiles/{id}", { params: { path: { id } } })));
  if (!result.ok) return result;
  refresh();
  return { ok: true };
}
