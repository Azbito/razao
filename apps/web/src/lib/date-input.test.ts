import { describe, expect, it } from "vitest";
import { addMonths, mask, monthGrid, problem, toDisplay, toIso } from "./date-input";

describe("campo de data", () => {
  it("põe as barras enquanto se digita", () => {
    expect(mask("date", "01032027")).toBe("01/03/2027");
    expect(mask("date", "1/3/2027")).toBe("01/03/2027");
    expect(mask("date", "01/")).toBe("01/");
    expect(mask("datetime", "010320271430")).toBe("01/03/2027 14:30");
  });

  it("converte o ISO colado", () => {
    expect(mask("date", "2027-03-01")).toBe("01/03/2027");
    expect(mask("month", "2027-03")).toBe("03/2027");
    expect(toIso("datetime", "2027-03-02T10:00")).toBe("2027-03-02T10:00");
  });

  it("só aceita data completa e que existe", () => {
    expect(toIso("date", "31/02/2027")).toBeNull();
    expect(toIso("date", "01/03/27")).toBeNull();
    expect(toIso("month", "13/2027")).toBeNull();
    expect(toIso("datetime", "01/03/2027")).toBeNull();
    expect(toIso("datetime", "01/03/2027 24:00")).toBeNull();
  });

  it("explica o que está fora do intervalo", () => {
    expect(problem("month", "02/2027", "2027-03")).toBe("Escolha a partir de 03/2027.");
    expect(problem("date", "02/03/2027", undefined, "2027-03-01")).toBe("Escolha até 01/03/2027.");
    expect(problem("date", "")).toBe("");
    expect(toDisplay("date", "")).toBe("");
    expect(problem("datetime", "01/03/2027 ")).toBe("Falta a hora, como 14:30.");
  });

  it("monta o mês começando no domingo, sem estourar o fim do mês", () => {
    expect(monthGrid("2027-03")[0][0]).toBe("2027-02-28");
    expect(addMonths("2027-01-31", 1)).toBe("2027-02-28");
    expect(addMonths("2027-01", -1)).toBe("2026-12");
  });
});

it("data com hora completa serve, e só a data pede a hora", () => {
  expect(problem("datetime", "02/04/2027 10:00")).toBe("");
  expect(problem("datetime", "02/04/2027")).toMatch(/^Falta a hora/);
});
