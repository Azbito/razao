"use server";

import { redirect } from "next/navigation";
import { act, type ActionState } from "@/lib/action";
import { unwrap, type Schemas } from "@/lib/api/client";
import { formReader, oneOf } from "@/lib/form-data";

/** datetime-local não tem fuso. A tela pede o horário de Brasília, que é o que a emissão também usa. */
const withBrasiliaOffset = (local = "") => (/T\d{2}:\d{2}$/.test(local) ? `${local}:00-03:00` : `${local}-03:00`);

function documentBody(form: FormData): Schemas["NewTaxDocument"] {
  const { text, decimal, digits, lines, checked } = formReader(form);
  const rates = (prefix: string) => {
    const cbs = decimal(`${prefix}.cbs`);
    const ibsState = decimal(`${prefix}.ibsState`);
    const ibsCity = decimal(`${prefix}.ibsCity`);
    if (cbs === undefined && ibsState === undefined && ibsCity === undefined) return undefined;
    // Faltou uma: NaN vira null no JSON, e a API aponta o campo que faltou.
    return { cbs: cbs ?? Number.NaN, ibsState: ibsState ?? Number.NaN, ibsCity: ibsCity ?? Number.NaN };
  };
  const type = oneOf(["PURCHASE", "SALE"], text("type"), "PURCHASE");
  const party = { taxId: text("partyTaxId"), name: text("partyName") };
  return {
    type,
    model: oneOf(["55", "65", "91"], text("model"), "55"),
    // Aceita a chave colada com espaços ou pontos. Pode ter letras: o CNPJ alfanumérico faz parte dela.
    accessKey: text("accessKey")?.replace(/[^0-9A-Za-z]/g, "").toUpperCase(),
    number: text("number") ?? "",
    series: text("series"),
    issuedAt: withBrasiliaOffset(text("issuedAt")),
    counterparty: party.taxId || party.name ? party : undefined,
    ipi: decimal("ipi"),
    icmsSt: decimal("icmsSt"),
    competence: text("competence"),
    issWithheld: checked("issWithheld"),
    federalWithheld: decimal("federalWithheld"),
    generatesCredit: type === "PURCHASE" ? !checked("noCredit") : undefined,
    items: lines("items").map((i) => {
      const code = digits(`items.${i}.classification`);
      const service = text(`items.${i}.nature`) === "service";
      return {
        description: text(`items.${i}.description`) ?? "",
        commodityCode: service ? undefined : code,
        serviceCode: service ? code : undefined,
        serviceListCode: service ? digits(`items.${i}.serviceListCode`) : undefined,
        iss: service ? decimal(`items.${i}.iss`) : undefined,
        taxSituation: text(`items.${i}.taxSituation`) ?? "",
        taxClassification: text(`items.${i}.taxClassification`) ?? "",
        quantity: decimal(`items.${i}.quantity`) ?? Number.NaN,
        unit: text(`items.${i}.unit`) ?? "",
        amount: decimal(`items.${i}.amount`) ?? Number.NaN,
        icms: decimal(`items.${i}.icms`),
        pis: decimal(`items.${i}.pis`),
        cofins: decimal(`items.${i}.cofins`),
        activityCode: text(`items.${i}.activityCode`),
        rates: rates(`items.${i}`),
      };
    }),
  };
}

export async function registerDocument(companyId: string, _: ActionState, form: FormData): Promise<ActionState> {
  const result = await act(form, async (client) =>
    unwrap(await client.POST("/api/companies/{companyId}/documents", { params: { path: { companyId } }, body: documentBody(form) })),
  );
  if (!result.ok) return result;
  redirect(`/empresas/${companyId}/documentos/${result.value.id}?registered=1`);
}
