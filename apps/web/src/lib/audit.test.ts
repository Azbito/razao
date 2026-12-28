import { expect, it } from "vitest";
import { readChanges, recordHref } from "./audit";

it("troca nomes do banco por nomes de tela", () => {
  expect(readChanges({ status: ["AUTHORIZED", "CANCELLED"], next_number: [7, 8], micro_entrepreneur: [false, true], cancelled_at: [null, "2027-03-01T02:30:00Z"] })).toEqual([
    { field: "Situação", before: "autorizada", after: "cancelada" },
    { field: "Próximo número", before: "7", after: "8" },
    { field: "MEI", before: "não", after: "sim" },
    { field: "Cancelado em", before: undefined, after: "28/02/2027, 23:30" },
  ]);
});

it("esconde ligações internas e aceita coluna que ainda não tem nome", () => {
  expect(readChanges({ tax_document_id: [null, "x"], brand_new: ["a", "b"] })).toEqual([{ field: "brand_new", before: "a", after: "b" }]);
});

it("criação e remoção não trazem mudanças", () => {
  expect(readChanges(null)).toEqual([]);
  expect(readChanges(undefined)).toEqual([]);
});

it("só liga registros que têm tela", () => {
  expect(recordHref("c", "invoice", "n")).toBe("/empresas/c/notas/n");
  expect(recordHref("c", "tax_period_closing", "n")).toBeNull();
});
