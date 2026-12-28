import { describe, expect, it } from "vitest";
import { ListView, parseListView } from "./list-view";

describe("parseListView", () => {
  it("lê a visão guardada", () => {
    expect(parseListView("cards")).toBe(ListView.CARDS);
    expect(parseListView("table")).toBe(ListView.TABLE);
  });

  it("volta para a grade sem escolha ou com valor desconhecido", () => {
    for (const value of [undefined, null, "", "CARDS", "lista"]) expect(parseListView(value)).toBe(ListView.TABLE);
  });
});
