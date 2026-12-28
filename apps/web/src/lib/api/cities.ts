import { act, type ActionFailure } from "@/lib/action";
import { unwrap, type Schemas } from "@/lib/api/client";
import { matchCity } from "@/lib/cities";
import { formReader } from "@/lib/form-data";

type City = Schemas["CitiesCity"];

/**
 * Os municípios que a pessoa escreveu, pelo nome do campo do formulário. O campo tem o nome; a API quer o código do IBGE.
 *
 * @param fields campo do formulário → campo do pedido, onde o erro aparece. Campo vazio fica de fora
 */
export async function readCities(form: FormData, fields: Record<string, string>): Promise<{ ok: true; value: Map<string, City> } | ActionFailure> {
  const { text } = formReader(form);
  const written = Object.keys(fields).flatMap((name) => {
    const value = text(name);
    return value ? [{ name, value }] : [];
  });
  const found = await act(null, (client) =>
    Promise.all(
      written.map(async ({ name, value }) => ({
        name,
        result: matchCity(value, unwrap(await client.GET("/api/cities", { params: { query: { search: value } } }))),
      })),
    ),
  );
  if (!found.ok) return found;
  const value = new Map<string, City>();
  const problems: Record<string, string> = {};
  for (const { name, result } of found.value) {
    if ("city" in result) value.set(name, result.city);
    else problems[fields[name]] = result.message;
  }
  if (Object.keys(problems).length > 0) return { ok: false, message: "Corrija o município e envie de novo.", fields: problems };
  return { ok: true, value };
}
