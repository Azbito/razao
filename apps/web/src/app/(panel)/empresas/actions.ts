"use server";

import { redirect } from "next/navigation";
import { refresh } from "next/cache";
import { act, type ActionState } from "@/lib/action";
import { readCities } from "@/lib/api/cities";
import { unwrap, type Schemas } from "@/lib/api/client";
import { formReader, oneOf } from "@/lib/form-data";

const CITY_FIELDS = { city: "cityCode" };

function companyData(form: FormData, city?: Schemas["CitiesCity"]): Schemas["CompanyUpdate"] {
  const { text, checked } = formReader(form);
  const regime = oneOf(["REGULAR", "SIMPLIFIED"], text("regime"), "REGULAR");
  return {
    legalName: text("legalName") ?? "",
    state: city?.state ?? "",
    cityCode: city?.code ?? Number.NaN,
    regime,
    // No Simples a tela não pergunta: a API usa o padrão.
    recoversIcms: regime === "REGULAR" ? checked("recoversIcms") : undefined,
    recoversPisCofins: regime === "REGULAR" ? checked("recoversPisCofins") : undefined,
  };
}

export async function createCompany(_: ActionState, form: FormData): Promise<ActionState> {
  const cities = await readCities(form, CITY_FIELDS);
  if (!cities.ok) return cities;
  const taxId = formReader(form).text("taxId") ?? "";
  const result = await act(form, async (client) => unwrap(await client.POST("/api/companies", { body: { taxId, ...companyData(form, cities.value.get("city")) } })));
  if (!result.ok) return result;
  redirect(`/empresas/${result.value.id}/emissao`);
}

export async function updateCompany(id: string, _: ActionState, form: FormData): Promise<ActionState> {
  const cities = await readCities(form, CITY_FIELDS);
  if (!cities.ok) return cities;
  const result = await act(form, async (client) => unwrap(await client.PUT("/api/companies/{id}", { params: { path: { id } }, body: companyData(form, cities.value.get("city")) })));
  if (!result.ok) return result;
  refresh();
  return { ok: true, message: "Cadastro salvo." };
}
