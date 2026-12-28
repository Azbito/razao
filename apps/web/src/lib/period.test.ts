import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { currentMonth, today } from "./format";
import { monthBounds, monthFromQuery, pageFromQuery, periodFromQuery, shiftMonth, yearOf } from "./period";

beforeEach(() => {
  vi.useFakeTimers();
  // 23h30 do dia 28 em São Paulo; em UTC já é 1º de março.
  vi.setSystemTime("2027-03-01T02:30:00Z");
});
afterEach(() => vi.useRealTimers());

it("hoje e o mês atual seguem São Paulo, não o relógio do servidor", () => {
  expect(today()).toBe("2027-02-28");
  expect(currentMonth()).toBe("2027-02");
});

it("o relógio adiantado de demonstração vale para as telas", () => {
  vi.stubEnv("RAZAO_CLOCK_OFFSET", "P31D");
  expect(today()).toBe("2027-03-31");
  vi.stubEnv("RAZAO_CLOCK_OFFSET", "PT0S");
  expect(today()).toBe("2027-02-28");
  vi.unstubAllEnvs();
});

it("monthBounds acerta fevereiro e o ano bissexto", () => {
  expect(monthBounds("2027-02")).toEqual({ from: "2027-02-01", to: "2027-02-28" });
  expect(monthBounds("2028-02").to).toBe("2028-02-29");
  expect(monthBounds("2026-12").to).toBe("2026-12-31");
});

it("shiftMonth vira o ano nos dois sentidos", () => {
  expect(shiftMonth("2027-01", -1)).toBe("2026-12");
  expect(shiftMonth("2026-12-31", 1)).toBe("2027-01");
  expect(shiftMonth("2026-08-31", -6)).toBe("2026-02");
});

it("yearOf cobre o ano inteiro", () => expect(yearOf("2026-05-10")).toEqual({ from: "2026-01-01", to: "2026-12-31" }));

describe("parâmetros da URL", () => {
  it("mês inválido vira o atual", () => {
    for (const period of ["2027-13", "2027-00", "março", "", undefined]) expect(monthFromQuery({ period })).toBe("2027-02");
    expect(monthFromQuery({ period: ["2026-01", "2026-02"] })).toBe("2027-02");
    expect(monthFromQuery({ period: "2026-11" })).toBe("2026-11");
  });

  it("período livre vale mais que o mês, e pontas trocadas são corrigidas", () => {
    expect(periodFromQuery({ from: "2026-05-10", to: "2026-05-01", period: "2026-11" })).toEqual({ from: "2026-05-01", to: "2026-05-10" });
  });

  it("data que não existe é ignorada", () => {
    expect(periodFromQuery({ from: "2026-02-31", to: "2026-03-01", period: "2026-11" })).toEqual(monthBounds("2026-11"));
  });

  it("a página da URL começa em 1 e a da API em 0", () => {
    expect([undefined, "1", "2", "0", "-4", "x"].map((page) => pageFromQuery({ page }))).toEqual([0, 0, 1, 0, 0, 0]);
  });
});
