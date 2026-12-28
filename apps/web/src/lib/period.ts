import { currentMonth } from "./format";

export type Period = { from: string; to: string };

export type Query = Record<string, string | string[] | undefined>;

const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;
const MONTH = /^\d{4}-(0[1-9]|1[0-2])$/;

export const queryText = (query: Query, name: string) => {
  const value = query[name];
  return typeof value === "string" ? value.trim() : "";
};

/** ?page=2 → 1: na URL a contagem começa em 1, na API em 0. */
export const pageFromQuery = (query: Query) => Math.max(0, (Number.parseInt(queryText(query, "page"), 10) || 1) - 1);

/** ?period=AAAA-MM. Sem um mês válido, o atual. */
export const monthFromQuery = (query: Query) => (MONTH.test(queryText(query, "period")) ? queryText(query, "period") : currentMonth());

/** Recusa também datas que não existem, como 2026-02-31. */
function isDate(value: string) {
  if (!ISO_DATE.test(value)) return false;
  const date = new Date(`${value}T00:00:00Z`);
  return !Number.isNaN(date.getTime()) && date.toISOString().startsWith(value);
}

export function monthBounds(month: string): Period {
  const [year, monthNumber] = month.split("-").map(Number);
  const lastDay = new Date(Date.UTC(year, monthNumber, 0)).getUTCDate();
  return { from: `${month}-01`, to: `${month}-${String(lastDay).padStart(2, "0")}` };
}

/** ?from=&to= (período livre) ou ?period=AAAA-MM (um mês). Sem nada válido, o mês atual. */
export function periodFromQuery(query: Query): Period {
  const [from, to] = [queryText(query, "from"), queryText(query, "to")];
  if (isDate(from) && isDate(to)) {
    // Pontas trocadas dariam uma lista vazia sem explicação.
    return from <= to ? { from, to } : { from: to, to: from };
  }
  return monthBounds(monthFromQuery(query));
}

/** O mês a `offset` meses de uma data ou mês. */
export function shiftMonth(date: string, offset: number) {
  const [year, monthNumber] = date.split("-").map(Number);
  return new Date(Date.UTC(year, monthNumber - 1 + offset, 1)).toISOString().slice(0, 7);
}

export function yearOf(date: string): Period {
  const year = date.slice(0, 4);
  return { from: `${year}-01-01`, to: `${year}-12-31` };
}

export const periodHref = ({ from, to }: Period) => `?from=${from}&to=${to}`;
