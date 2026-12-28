import { describe, expect, it } from "vitest";
import { decimalInput, formReader, oneOf, parseDecimal } from "./form-data";

const form = (values: Record<string, string>) => {
  const data = new FormData();
  for (const [name, value] of Object.entries(values)) data.append(name, value);
  return data;
};

describe("parseDecimal", () => {
  it.each([
    ["1.234,56", 1234.56],
    ["1.200", 1200],
    ["12.345.678", 12345678],
    ["8.5", 8.5],
    ["8,5", 8.5],
    ["1.2345", 1.2345],
    [" 1 000,00 ", 1000],
    ["-3,1", -3.1],
    ["0", 0],
  ])("%s vira %d", (text, expected) => expect(parseDecimal(text)).toBe(expected));

  it.each(["", "abc", "1,2,3", "12x"])("%j não é número", (text) => expect(parseDecimal(text)).toBeNaN());

  it("lê de volta o que decimalInput escreve", () => {
    for (const value of [0, 0.65, 18, 1234.5678]) expect(parseDecimal(decimalInput(value))).toBe(value);
  });
});

describe("formReader", () => {
  it("trata campo vazio como ausente", () => {
    const { text, decimal, digits, file } = formReader(form({ name: "  ", rate: "", taxId: "./-" }));
    expect([text("name"), decimal("rate"), digits("taxId"), file("xml"), text("missing")]).toEqual(Array(5).fill(undefined));
  });

  it("lista as linhas que sobraram depois de uma remoção, em ordem numérica", () => {
    const { lines } = formReader(form({ "items.10.code": "c", "items.0.code": "a", "items.2.code": "b", "items.2.unit": "UN", "other.1.code": "x", items: "y" }));
    expect(lines("items")).toEqual([0, 2, 10]);
  });
});

it("oneOf troca valor fora do contrato pelo padrão", () => {
  expect(oneOf(["D", "C"], "C", "D")).toBe("C");
  expect(oneOf(["D", "C"], "X", "D")).toBe("D");
  expect(oneOf(["D", "C"], undefined, "D")).toBe("D");
});
