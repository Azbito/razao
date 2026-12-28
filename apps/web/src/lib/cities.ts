import type { Schemas } from "@/lib/api/client";

type City = Schemas["CitiesCity"];

/** "Curitiba - PR", como a busca da API também entende. */
export const cityLabel = ({ name, state }: Pick<City, "name" | "state">) => `${name} - ${state}`;

const plain = (text: string) => text.normalize("NFD").replace(/\p{M}/gu, "").trim().toLowerCase();

/** O município que a pessoa escreveu, ou o que dizer a ela quando o texto não aponta para um só. */
export function matchCity(text: string, found: City[]): { city: City } | { message: string } {
  const wanted = plain(text);
  const matches = found.filter((city) => [cityLabel(city), city.name, String(city.code)].some((name) => plain(name) === wanted));
  if (matches.length === 1) return { city: matches[0] };
  if (matches.length > 1) return { message: `Há ${matches.length} municípios com esse nome. Escreva com a UF: ${matches.map(cityLabel).join(", ")}.` };
  return { message: `Nenhum município se chama "${text}". Escreva o nome e a UF, como em Curitiba - PR.` };
}
