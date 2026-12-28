"use client";

import { useEffect, useState, type ComponentProps } from "react";
import { Select, type SelectOption } from "./select";
import { Field, Input } from "./ui";

let table: Promise<SelectOption[]> | undefined;

const isClassification = (item: unknown): item is { code: string; description: string } =>
  typeof item === "object" && item !== null && "code" in item && typeof item.code === "string" && "description" in item && typeof item.description === "string";

/** A tabela é a mesma para a tela inteira: um pedido só, repetido apenas se falhar. */
function classifications() {
  table ??= fetch("/referencia/classificacoes")
    .then(async (response) => {
      const found: unknown = response.ok ? await response.json() : [];
      const options = Array.isArray(found)
        ? found.filter(isClassification).map(({ code, description }) => ({ value: code, label: `${code}, ${description}` }))
        : [];
      if (options.length === 0) table = undefined;
      return options;
    })
    .catch(() => {
      table = undefined;
      return [];
    });
  return table;
}

type ClassificationProps = {
  label: string;
  name: string;
  defaultValue?: string;
  /** Primeira opção, para "deixar como está no perfil". */
  emptyLabel?: string;
  /** O CST são os três primeiros dígitos da classificação. */
  onCode?: (code: string) => void;
  error?: string;
  hint?: string;
  className?: string;
};

/** cClassTrib escolhido pelo nome. Sem a tabela da Receita, o campo continua aceitando o código digitado. */
export function ClassificationField({ label, name, defaultValue = "", emptyLabel, onCode, error, hint, className }: ClassificationProps) {
  const [options, setOptions] = useState<SelectOption[]>([]);
  const [code, setCode] = useState(defaultValue);

  useEffect(() => {
    let mounted = true;
    void classifications().then((found) => mounted && setOptions(found));
    return () => {
      mounted = false;
    };
  }, []);

  function choose(next: string) {
    setCode(next);
    onCode?.(next);
  }

  // Código salvo que saiu da tabela continua aparecendo, em vez de ser trocado calado.
  const unlisted = code && !options.some((option) => option.value === code) ? [{ value: code, label: code }] : [];
  const all = [...(emptyLabel ? [{ value: "", label: emptyLabel }] : []), ...unlisted, ...options];

  return (
    <Field label={label} error={error} hint={hint} className={className}>
      {options.length > 0 ? (
        <Select name={name} value={code} onValueChange={choose} options={all} />
      ) : (
        <Input name={name} value={code} onChange={(event) => choose(event.target.value)} inputMode="numeric" pattern="\d{6}" title="6 dígitos" autoComplete="off" />
      )}
    </Field>
  );
}

const PAUSE_MS = 300;

/** Nome oficial do NCM ou NBS digitado. Vazio enquanto o código está incompleto ou a Receita não responde. */
export function useOfficialName(code: string, length: 8 | 9) {
  const digits = code.replace(/\D/g, "");
  const complete = digits.length === length;
  const [found, setFound] = useState<{ code: string; name: string } | null>(null);

  useEffect(() => {
    if (!complete) return;
    const controller = new AbortController();
    const timer = setTimeout(async () => {
      try {
        const response = await fetch(`/referencia/codigos?${new URLSearchParams({ code: digits })}`, { signal: controller.signal });
        const answer: unknown = response.ok ? await response.json() : null;
        if (typeof answer !== "object" || answer === null) return;
        const description = "description" in answer && typeof answer.description === "string" ? answer.description : null;
        setFound({ code: digits, name: description ?? "Este código não está na tabela vigente da Receita." });
      } catch {
        // Sem o nome o campo continua valendo.
      }
    }, PAUSE_MS);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [digits, complete]);

  return complete && found?.code === digits ? found.name : undefined;
}

type CodeProps = Omit<ComponentProps<typeof Input>, "defaultValue" | "onChange"> & {
  label: string;
  length: 8 | 9;
  defaultValue?: string;
  error?: string;
  hint?: string;
  fieldClassName?: string;
};

/** NCM ou NBS digitado, com o nome oficial logo abaixo. */
export function OfficialCodeField({ label, length, defaultValue = "", error, hint, fieldClassName, ...props }: CodeProps) {
  const [code, setCode] = useState(defaultValue);
  const official = useOfficialName(code, length);
  return (
    <Field label={label} error={error} hint={official ? <span className="line-clamp-3" title={official}>{official}</span> : (hint ?? `${length} dígitos`)} className={fieldClassName}>
      <Input {...props} value={code} onChange={(event) => setCode(event.target.value)} inputMode="numeric" autoComplete="off" />
    </Field>
  );
}
