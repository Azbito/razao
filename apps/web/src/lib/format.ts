const reais = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });
const numero = new Intl.NumberFormat("pt-BR", { maximumFractionDigits: 4 });
const dataHora = new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeStyle: "short", timeZone: "America/Sao_Paulo" });
const data = new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeZone: "UTC" });

export const moeda = (v: number | string | null | undefined) => (v == null ? "—" : reais.format(Number(v)));
export const decimal = (v: number | string | null | undefined) => (v == null ? "—" : numero.format(Number(v)));
export const percentual = (v: number | string | null | undefined) => (v == null ? "—" : `${numero.format(Number(v))}%`);
export const formatarDataHora = (v?: string | null) => (v ? dataHora.format(new Date(v)) : "—");
export const formatarData = (v?: string | null) => (v ? data.format(new Date(`${v}T00:00:00Z`)) : "—");

/** 12ABC34501DE35 → 12.ABC.345/01DE-35 (vale para o CNPJ alfanumérico). */
export function cnpj(v: string) {
  return v.length === 14 ? `${v.slice(0, 2)}.${v.slice(2, 5)}.${v.slice(5, 8)}/${v.slice(8, 12)}-${v.slice(12)}` : v;
}

export function documentoFederal(v: string) {
  return v.length === 11 ? `${v.slice(0, 3)}.${v.slice(3, 6)}.${v.slice(6, 9)}-${v.slice(9)}` : cnpj(v);
}

/** 2026-11 → "novembro de 2026" */
export function competencia(v: string) {
  const [ano, mes] = v.split("-").map(Number);
  return new Intl.DateTimeFormat("pt-BR", { month: "long", year: "numeric", timeZone: "UTC" }).format(Date.UTC(ano, mes - 1, 1));
}

/** Mês atual em São Paulo, AAAA-MM. Chamar só em código dinâmico (depende do relógio). */
export function competenciaAtual() {
  const partes = new Intl.DateTimeFormat("en-CA", { year: "numeric", month: "2-digit", timeZone: "America/Sao_Paulo" }).formatToParts(new Date());
  return `${partes.find((p) => p.type === "year")!.value}-${partes.find((p) => p.type === "month")!.value}`;
}

export function limitesDoMes(comp: string) {
  const [ano, mes] = comp.split("-").map(Number);
  const fim = new Date(Date.UTC(ano, mes, 0)).getUTCDate();
  return { de: `${comp}-01`, ate: `${comp}-${String(fim).padStart(2, "0")}` };
}

export const COMPETENCIA = /^\d{4}-(0[1-9]|1[0-2])$/;
