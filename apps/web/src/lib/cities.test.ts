import { expect, it } from "vitest";
import { matchCity } from "./cities";

const found = [
  { code: 2901957, name: "Bom Jesus da Lapa", state: "BA" },
  { code: 2201903, name: "Bom Jesus", state: "PI" },
  { code: 4302303, name: "Bom Jesus", state: "RS" },
  { code: 3554003, name: "Tatuí", state: "SP" },
];

it("acha com ou sem acento, pelo nome, com a UF ou pelo código", () => {
  for (const text of ["tatui", "Tatuí - SP", " TATUÍ ", "3554003"]) expect(matchCity(text, found)).toEqual({ city: found[3] });
});

it("nome que se repete pede a UF e mostra as opções", () => {
  expect(matchCity("Bom Jesus", found)).toEqual({ message: expect.stringContaining("Bom Jesus - PI, Bom Jesus - RS") });
  expect(matchCity("bom jesus - rs", found)).toEqual({ city: found[2] });
});

it("não adivinha a partir de um pedaço do nome", () => {
  expect(matchCity("Tat", found)).toHaveProperty("message");
});
