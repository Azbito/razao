/** Leitura de formulários: texto, números em pt-BR e linhas repetidas (items.0.commodityCode, lines.1.account…). */

/** Campo escondido com a chave que impede o mesmo envio de entrar duas vezes. */
export const IDEMPOTENCY_FIELD = "idempotencyKey";

const GROUPED_THOUSANDS = /^\d{1,3}(\.\d{3})+$/;

/**
 * "1.234,56" → 1234.56, "1.200" → 1200 (ponto é milhar em pt-BR), "8.5" → 8.5.
 * Texto que não é número vira NaN: no JSON sai como null, e a API devolve o erro do campo.
 */
export function parseDecimal(text: string) {
  const value = text.replace(/\s/g, "");
  if (value === "") return Number.NaN;
  if (value.includes(",") || GROUPED_THOUSANDS.test(value)) {
    return Number(value.replaceAll(".", "").replace(",", "."));
  }
  return Number(value);
}

/** Número da API → valor inicial de um campo, com vírgula: parseDecimal lê de volta o mesmo número. */
export const decimalInput = (value: number | null | undefined) => (value == null ? "" : String(value).replace(".", ","));

export function formReader(form: FormData) {
  const text = (name: string) => {
    const value = form.get(name);
    return typeof value === "string" && value.trim() !== "" ? value.trim() : undefined;
  };
  return {
    text,
    decimal: (name: string) => {
      const value = text(name);
      return value === undefined ? undefined : parseDecimal(value);
    },
    digits: (name: string) => text(name)?.replace(/\D/g, "") || undefined,
    checked: (name: string) => form.get(name) === "on",
    file: (name: string) => {
      const value = form.get(name);
      return value instanceof File && value.size > 0 ? value : undefined;
    },
    /** Índices presentes em `${list}.N.campo`, em ordem. Remover uma linha não deixa buraco no pedido. */
    lines: (list: string) => {
      const indexes = new Set<number>();
      for (const key of form.keys()) {
        const [name, index] = key.split(".");
        if (name === list && /^\d+$/.test(index ?? "")) indexes.add(Number(index));
      }
      return [...indexes].sort((a, b) => a - b);
    },
  };
}

/** Valor do formulário que precisa ser um dos aceitos pelo contrato; fora da lista, usa o padrão. */
export function oneOf<const T extends string>(allowed: readonly T[], value: string | undefined, fallback: NoInfer<T>): T {
  return allowed.find((option) => option === value) ?? fallback;
}
