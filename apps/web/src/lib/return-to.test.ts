import { expect, it } from "vitest";
import { safePath } from "./return-to";

it("volta para uma página deste site", () => expect(safePath("/empresas/1/notas?period=2026-11")).toBe("/empresas/1/notas?period=2026-11"));

it.each(["//outro.com", "/\\outro.com", "https://outro.com", "javascript:alert(1)", "", undefined, ["/a"]])("%j vira a página inicial", (value) =>
  expect(safePath(value)).toBe("/"),
);
