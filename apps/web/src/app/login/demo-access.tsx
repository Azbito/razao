"use client";

import { useState } from "react";
import { Check, Copy } from "lucide-react";

const items = [
  { text: "admin.tatui" },
  { text: "contador.tatui" },
  { text: "auditor.tatui" },
  { text: "razao", prefix: "senha" },
];

/** Acesso de demonstração em pílulas, no rodapé do painel de entrada. Clicar copia. */
export function DemoAccess() {
  const [copied, setCopied] = useState<string | null>(null);

  async function copy(text: string) {
    try {
      await navigator.clipboard.writeText(text);
      setCopied(text);
      window.setTimeout(() => setCopied((current) => (current === text ? null : current)), 1600);
    } catch {
      // Sem permissão de área de transferência: o texto continua visível para copiar à mão.
    }
  }

  return (
    <section aria-labelledby="demo-access" className="border-t border-contrast-ink/10 pt-5">
      <h3 id="demo-access" className="text-xs font-semibold text-contrast-ink">
        Acesso de demonstração
      </h3>
      <ul className="mt-3 flex flex-wrap gap-2">
        {items.map((item) => {
          const done = copied === item.text;
          const Icon = done ? Check : Copy;
          return (
            <li key={item.text}>
              <button
                type="button"
                onClick={() => copy(item.text)}
                className="group flex items-center gap-2 rounded-full border border-contrast-ink/15 py-1.5 pr-1.5 pl-3.5 text-sm text-contrast-ink transition-colors duration-200 hover:border-contrast-ink/40"
              >
                <span className="sr-only">Copiar</span>
                {item.prefix && <span className="text-contrast-muted">{item.prefix}</span>}
                <span className="font-medium">{item.text}</span>
                <span className="grid size-6 place-items-center rounded-full bg-contrast-chip text-contrast-muted transition-colors duration-200 group-hover:text-contrast-ink">
                  <Icon aria-hidden="true" strokeWidth={2} className="size-3" />
                </span>
              </button>
            </li>
          );
        })}
      </ul>
      <p className="mt-3 text-xs text-contrast-muted">O admin libera o que cada um vê; contador e auditor começam sem acesso.</p>
      <p aria-live="polite" className="sr-only">
        {copied ? `${copied} copiado` : ""}
      </p>
    </section>
  );
}
