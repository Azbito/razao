"use client";

import { Autocomplete } from "@base-ui/react/autocomplete";
import { useEffect, useId, useRef, useState } from "react";
import { Field, inputStyle } from "./ui";

const PAUSE_MS = 200;

type Props = { label: string; name: string; error?: string; hint?: string; required?: boolean; defaultValue?: string; className?: string };

/**
 * Município pelo nome, com sugestões enquanto se escreve. Quem transforma o nome no código do IBGE é a
 * Server Action: sem as sugestões (rede lenta, por exemplo), escrever "Curitiba - PR" funciona igual.
 */
export function CityField({ label, name, error, hint, required, defaultValue, className }: Props) {
  const inputId = useId();
  const [suggestions, setSuggestions] = useState<string[]>([]);
  const [typed, setTyped] = useState(defaultValue ?? "");
  const [wanted, setWanted] = useState(false);
  // Nome já completo não precisa de lista aberta por cima do resto do formulário.
  const offered = suggestions.includes(typed) ? [] : suggestions;
  const pending = useRef<AbortController | null>(null);
  useEffect(() => () => pending.current?.abort(), []);

  async function suggest(text: string) {
    pending.current?.abort();
    if (text.trim().length < 2) return setSuggestions([]);
    if (suggestions.includes(text)) return;
    const { signal } = (pending.current = new AbortController());
    await new Promise((resolve) => setTimeout(resolve, PAUSE_MS));
    if (signal.aborted) return;
    try {
      const response = await fetch(`/municipios?${new URLSearchParams({ search: text })}`, { signal });
      const found: unknown = response.ok ? await response.json() : [];
      if (Array.isArray(found)) setSuggestions(found.filter((city) => typeof city === "string"));
    } catch {
      // Sem sugestões o campo continua valendo.
    }
  }

  return (
    <Field htmlFor={inputId} label={label} error={error} hint={hint} className={className}>
      <Autocomplete.Root
        items={offered}
        mode="none"
        value={typed}
        onValueChange={(text) => {
          setTyped(text);
          void suggest(text);
        }}
        open={wanted && offered.length > 0}
        onOpenChange={setWanted}
      >
        <Autocomplete.Input id={inputId} onBlur={() => setWanted(false)} name={name} required={required} placeholder="Curitiba - PR" autoComplete="off" className={inputStyle} />
        <Autocomplete.Portal>
          <Autocomplete.Positioner sideOffset={6} className="z-50">
            <Autocomplete.Popup className="max-h-[min(18rem,var(--available-height))] w-(--anchor-width) overflow-y-auto rounded-notice border border-line-strong bg-surface p-1 text-sm text-ink shadow-lg shadow-black/15 empty:hidden">
              <Autocomplete.List>
                {(city: string) => (
                  <Autocomplete.Item key={city} value={city} className="cursor-pointer rounded-field px-2 py-1.5 data-highlighted:bg-raised">
                    {city}
                  </Autocomplete.Item>
                )}
              </Autocomplete.List>
            </Autocomplete.Popup>
          </Autocomplete.Positioner>
        </Autocomplete.Portal>
      </Autocomplete.Root>
    </Field>
  );
}
