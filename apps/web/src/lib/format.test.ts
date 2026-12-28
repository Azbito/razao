import { expect, it } from "vitest";
import { count, formatDate, formatDateTime, formatTaxId, money, monthLabel, percent } from "./format";

/** O Intl separa "R$" do valor com um espaço que não quebra linha. */
const plain = (text: string) => text.replace(/\s/g, " ");

it("valores em reais, com zero diferente de ausente", () => {
  expect(plain(money(1234.5))).toBe("R$ 1.234,50");
  expect(plain(money(0))).toBe("R$ 0,00");
  expect(money(undefined)).toBe("—");
  expect(percent(10.4)).toBe("10,4%");
});

it("data pura não muda de dia com o fuso, e data com hora aparece no horário de São Paulo", () => {
  expect(formatDate("2027-03-01")).toBe("01/03/2027");
  expect(formatDateTime("2027-03-01T02:30:00Z")).toBe("28/02/2027, 23:30");
});

it("CPF, CNPJ e CNPJ alfanumérico", () => {
  expect(formatTaxId("12345678909")).toBe("123.456.789-09");
  expect(formatTaxId("11222333000181")).toBe("11.222.333/0001-81");
  expect(formatTaxId("12ABC34501DE35")).toBe("12.ABC.345/01DE-35");
  expect(formatTaxId("123")).toBe("123");
});

it("mês por extenso e contagem", () => {
  expect(monthLabel("2027-01")).toBe("janeiro de 2027");
  expect(count(1, "nota", "notas")).toBe("1 nota");
  expect(count(0, "nota", "notas")).toBe("0 notas");
});
