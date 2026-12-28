"use server";

import { redirect } from "next/navigation";
import { act, type ActionState } from "@/lib/action";
import { readCities } from "@/lib/api/cities";
import { unwrap, type Schemas } from "@/lib/api/client";
import { formReader } from "@/lib/form-data";

type Preview = Schemas["ServiceInvoicePreview"];
type Cities = Map<string, Schemas["CitiesCity"]>;

const CITY_FIELDS = { customerCity: "customer.address.cityCode", placeCity: "placeCityCode" };

function invoiceBody(form: FormData, cities: Cities): Schemas["NewServiceInvoice"] {
  const { text, decimal, digits, checked } = formReader(form);
  return {
    profileId: text("profileId") ?? "",
    competence: text("competence"),
    placeCityCode: cities.get("placeCity")?.code,
    description: text("description"),
    amount: decimal("amount") ?? Number.NaN,
    discount: decimal("discount"),
    issWithheld: checked("issWithheld"),
    contributions: decimal("contributions"),
    socialSecurity: decimal("socialSecurity"),
    incomeTax: decimal("incomeTax"),
    additionalInformation: text("additionalInformation"),
    customer: {
      taxId: text("taxId") ?? "",
      name: text("name") ?? "",
      municipalRegistration: text("municipalRegistration")?.replace(/[^0-9A-Za-z]/g, ""),
      email: text("email"),
      phone: digits("phone"),
      address: {
        street: text("street") ?? "",
        number: text("addressNumber") ?? "",
        complement: text("complement"),
        district: text("district") ?? "",
        cityCode: cities.get("customerCity")?.code ?? Number.NaN,
        postalCode: digits("postalCode") ?? "",
      },
    },
  };
}

export async function previewServiceInvoice(companyId: string, _: ActionState<Preview>, form: FormData): Promise<ActionState<Preview>> {
  const cities = await readCities(form, CITY_FIELDS);
  if (!cities.ok) return cities;
  // Sem chave de reenvio: a prévia não grava nada, e a resposta guardada ficaria velha.
  const result = await act(null, async (client) =>
    unwrap(await client.POST("/api/companies/{companyId}/service-invoices/preview", { params: { path: { companyId } }, body: invoiceBody(form, cities.value) })),
  );
  return result.ok ? { ok: true, data: result.value } : result;
}

/** Autorizada ou aguardando resposta, a pessoa vai para a nota. Recusada, continua no formulário para corrigir. */
export async function issueServiceInvoice(companyId: string, _: ActionState, form: FormData): Promise<ActionState> {
  const cities = await readCities(form, CITY_FIELDS);
  if (!cities.ok) return cities;
  const result = await act(form, async (client) =>
    unwrap(await client.POST("/api/companies/{companyId}/service-invoices", { params: { path: { companyId } }, body: invoiceBody(form, cities.value) })),
  );
  if (!result.ok) return result;
  redirect(`/empresas/${companyId}/notas/servicos/${result.value.id}`);
}
