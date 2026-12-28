const currency = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });
const number = new Intl.NumberFormat("pt-BR", { maximumFractionDigits: 4 });
const dateTime = new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeStyle: "short", timeZone: "America/Sao_Paulo" });
const date = new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeZone: "UTC" });
const month = new Intl.DateTimeFormat("pt-BR", { month: "long", year: "numeric", timeZone: "UTC" });
const isoDate = new Intl.DateTimeFormat("en-CA", { timeZone: "America/Sao_Paulo" });

const EMPTY = "—";

export const money = (value: number | null | undefined) => (value == null ? EMPTY : currency.format(value));
export const decimal = (value: number | null | undefined) => (value == null ? EMPTY : number.format(value));
export const percent = (value: number | null | undefined) => (value == null ? EMPTY : `${number.format(value)}%`);
export const formatDateTime = (value?: string | null) => (value ? dateTime.format(new Date(value)) : EMPTY);
export const formatDate = (value?: string | null) => (value ? date.format(new Date(`${value.slice(0, 10)}T00:00:00Z`)) : EMPTY);

/** "1 nota", "3 notas" */
export const count = (total: number, one: string, many: string) => `${number.format(total)} ${total === 1 ? one : many}`;

/** CPF ou CNPJ: 12ABC34501DE35 → 12.ABC.345/01DE-35 (vale para o CNPJ alfanumérico). */
export function formatTaxId(value = "") {
  if (value.length === 11) return `${value.slice(0, 3)}.${value.slice(3, 6)}.${value.slice(6, 9)}-${value.slice(9)}`;
  if (value.length === 14) return `${value.slice(0, 2)}.${value.slice(2, 5)}.${value.slice(5, 8)}/${value.slice(8, 12)}-${value.slice(12)}`;
  return value;
}

/** Código da lista nacional de serviços: 010101 → 01.01.01 */
export const formatServiceCode = (code: string) => code.replace(/^(\d{2})(\d{2})(\d{2})$/, "$1.$2.$3");

/** Dias a mais no relógio, os mesmos da API (P120D). Só em demonstração e teste. */
const clockOffsetDays = () => Number(/^P(\d+)D$/.exec(process.env.RAZAO_CLOCK_OFFSET ?? "")?.[1] ?? 0);

/** Data de hoje em São Paulo, AAAA-MM-DD. Chamar só no servidor e em código dinâmico: depende do relógio. */
export const today = () => isoDate.format(Date.now() + clockOffsetDays() * 86_400_000);

/** Mês atual em São Paulo, AAAA-MM. Mesma regra: só em código dinâmico. */
export const currentMonth = () => today().slice(0, 7);

/** Primeiro mês com CBS e IBS cobrados, o mesmo da API (razao.fiscal.collection-start). */
export const COLLECTION_START = "2027-03";

/** 2026-11 → "novembro de 2026" */
export function monthLabel(value: string) {
  const [year, monthNumber] = value.split("-").map(Number);
  return month.format(Date.UTC(year, monthNumber - 1, 1));
}
