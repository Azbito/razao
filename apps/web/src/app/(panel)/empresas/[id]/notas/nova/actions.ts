"use server";

import { redirect } from "next/navigation";
import { act, type ActionState } from "@/lib/action";
import { readCities } from "@/lib/api/cities";
import { unwrap, type Schemas } from "@/lib/api/client";
import { formReader } from "@/lib/form-data";

type Preview = Schemas["InvoicePreview"];

const CITY_FIELDS = { city: "recipient.address.cityCode" };

/** FormData do formulário → corpo do POST. Itens vêm como items.0.code, items.0.commodityCode… */
function invoiceBody(form: FormData, city?: Schemas["CitiesCity"]): Schemas["NewInvoice"] {
  const { text, decimal, digits, lines } = formReader(form);
  return {
    profileId: text("profileId"),
    recipient: {
      taxId: text("taxId") ?? "",
      name: text("name") ?? "",
      stateRegistration: digits("stateRegistration") ?? text("stateRegistration")?.toUpperCase(),
      email: text("email"),
      address: {
        street: text("street") ?? "",
        number: text("addressNumber") ?? "",
        complement: text("complement"),
        district: text("district") ?? "",
        cityCode: city?.code ?? Number.NaN,
        city: city?.name ?? "",
        state: city?.state ?? "",
        postalCode: digits("postalCode") ?? "",
      },
    },
    items: lines("items").map((i) => ({
      code: text(`items.${i}.code`) ?? "",
      description: text(`items.${i}.description`) ?? "",
      commodityCode: digits(`items.${i}.commodityCode`) ?? "",
      quantity: decimal(`items.${i}.quantity`) ?? Number.NaN,
      unitPrice: decimal(`items.${i}.unitPrice`) ?? Number.NaN,
      unit: text(`items.${i}.unit`),
      operationCode: digits(`items.${i}.operationCode`),
      taxSituation: text(`items.${i}.taxSituation`),
      taxClassification: text(`items.${i}.taxClassification`),
      gtin: digits(`items.${i}.gtin`),
      substitutionCode: digits(`items.${i}.substitutionCode`),
      activityCode: text(`items.${i}.activityCode`),
      destinationIcmsRate: decimal(`items.${i}.destinationIcmsRate`),
      destinationFundRate: decimal(`items.${i}.destinationFundRate`),
    })),
    paymentMethod: text("paymentMethod"),
    additionalInformation: text("additionalInformation"),
  };
}

export async function previewInvoice(companyId: string, _: ActionState<Preview>, form: FormData): Promise<ActionState<Preview>> {
  const cities = await readCities(form, CITY_FIELDS);
  if (!cities.ok) return cities;
  // Sem chave de reenvio: a prévia não grava nada, e a resposta guardada ficaria velha.
  const result = await act(null, async (client) =>
    unwrap(await client.POST("/api/companies/{companyId}/invoices/preview", { params: { path: { companyId } }, body: invoiceBody(form, cities.value.get("city")) })),
  );
  return result.ok ? { ok: true, data: result.value } : result;
}

/** Autorizada ou aguardando a SEFAZ, a pessoa vai para a nota. Recusada, continua no formulário para corrigir. */
export async function issueInvoice(companyId: string, _: ActionState, form: FormData): Promise<ActionState> {
  const cities = await readCities(form, CITY_FIELDS);
  if (!cities.ok) return cities;
  const result = await act(form, async (client) =>
    unwrap(await client.POST("/api/companies/{companyId}/invoices", { params: { path: { companyId } }, body: invoiceBody(form, cities.value.get("city")) })),
  );
  if (!result.ok) return result;
  redirect(`/empresas/${companyId}/notas/${result.value.id}`);
}
