import { AREA, type Area } from "@/lib/permissions";

type Regime = "REGULAR" | "SIMPLIFIED";

const tabs: { path: string; label: string; areas: Area[]; only?: Regime }[] = [
  { path: "notas", label: "Notas fiscais", areas: [AREA.INVOICING] },
  { path: "documentos", label: "Documentos", areas: [AREA.DOCUMENTS] },
  { path: "creditos", label: "Créditos", areas: [AREA.DOCUMENTS], only: "REGULAR" },
  { path: "simples", label: "Alíquotas do Simples", areas: [AREA.TAXES], only: "SIMPLIFIED" },
  { path: "apuracao", label: "Apuração", areas: [AREA.TAXES] },
  { path: "receita", label: "Receita Federal", areas: [AREA.TAXES], only: "REGULAR" },
  { path: "lancamentos", label: "Lançamentos", areas: [AREA.ACCOUNTING] },
  { path: "balancete", label: "Balancete", areas: [AREA.ACCOUNTING] },
  { path: "emissao", label: "Emissão", areas: [AREA.INVOICING, AREA.CREDENTIALS] },
  { path: "cadastro", label: "Cadastro", areas: [AREA.COMPANIES] },
  { path: "historico", label: "Histórico", areas: [AREA.HISTORY] },
];

/** As abas do regime da empresa que a função da pessoa alcança. */
export const companyTabs = (regime: Regime, areas: Area[]) =>
  tabs.filter((tab) => (!tab.only || tab.only === regime) && tab.areas.some((area) => areas.includes(area)));
