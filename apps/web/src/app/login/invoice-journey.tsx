"use client";

import { useEffect, useId, useRef, useState, type KeyboardEvent } from "react";
import { BookOpenText, Calculator, FileCheck2, Scale } from "lucide-react";

/**
 * O cenário conferido em RazaoE2E: uma venda e uma compra de março de 2027 passam pela calculadora
 * da Receita e chegam à apuração. Abas padrão do WAI-ARIA: clique, setas, Home e End.
 * O estágio não avança no hover: o painel trocaria sob um ponteiro que só está passando.
 */
const stages = [
  {
    id: "invoice",
    label: "Nota de saída",
    value: "R$ 1.200,00",
    Icon: FileCheck2,
    highlight: { label: "Valor da operação", amount: "1.200,00" },
    title: "Curso livre vendido pela empresa",
    source: "Alíquotas de março de 2027: CBS de 10,4% e IBS de 0,1%",
    rows: [
      ["NBS", "1.2201.12.00"],
      ["CST / cClassTrib", "200 / 200028"],
      ["Valor da operação", "R$ 1.200,00"],
    ],
  },
  {
    id: "calculator",
    label: "Calculadora da Receita",
    value: "CBS R$ 49,92",
    Icon: Calculator,
    highlight: { label: "CBS calculada", amount: "49,92" },
    title: "Redução de 60% aplicada pela calculadora oficial",
    source: "Alíquotas de março de 2027: CBS de 10,4% e IBS de 0,1%",
    rows: [
      ["CBS · 4,16% efetiva", "R$ 49,92"],
      ["IBS estadual · 0,02%", "R$ 0,24"],
      ["IBS municipal · 0,02%", "R$ 0,24"],
    ],
  },
  {
    id: "entry",
    label: "Lançamento",
    value: "4 partidas",
    Icon: BookOpenText,
    highlight: { label: "A receber do cliente", amount: "1.250,40" },
    title: "Partidas dobradas geradas sozinhas",
    source: "Regras de contabilização do Razão",
    rows: [
      ["D 1.1.2.01 Clientes", "R$ 1.250,40"],
      ["C 3.1.1.01 Receita bruta", "R$ 1.200,00"],
      ["C 2.1.3.01 CBS a recolher", "R$ 49,92"],
      ["C 2.1.3.02 IBS a recolher", "R$ 0,48"],
    ],
  },
  {
    id: "tax-period",
    label: "Apuração",
    value: "Saldo R$ 262,08",
    Icon: Scale,
    highlight: { label: "Saldo credor de CBS", amount: "262,08" },
    title: "Com a compra de um notebook de R$ 3.000,00 no mesmo mês",
    source: "Com o crédito da compra confirmado pelo contador",
    rows: [
      ["Débito de CBS desta venda", "R$ 49,92"],
      ["Crédito de CBS da compra", "R$ 312,00"],
      ["CBS a recolher", "R$ 0,00"],
      ["Saldo credor para o mês seguinte", "R$ 262,08"],
    ],
  },
] as const;

export function InvoiceJourney() {
  const [active, setActive] = useState(0);
  const touched = useRef(false);
  const tabs = useRef<(HTMLButtonElement | null)[]>([]);
  const base = useId();

  // Uma vez, no carregamento: a nota avança até a calculadora, o passo que o Razão não reimplementa.
  useEffect(() => {
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const timer = window.setTimeout(() => {
      if (!touched.current) setActive(1);
    }, 1100);
    return () => window.clearTimeout(timer);
  }, []);

  function choose(index: number, focus = false) {
    touched.current = true;
    setActive(index);
    if (focus) tabs.current[index]?.focus();
  }

  function onKeyDown(event: KeyboardEvent<HTMLButtonElement>, index: number) {
    const total = stages.length;
    const target = { ArrowRight: (index + 1) % total, ArrowLeft: (index - 1 + total) % total, Home: 0, End: total - 1 }[event.key];
    if (target !== undefined) {
      event.preventDefault();
      choose(target, true);
    }
  }

  const stage = stages[active];

  return (
    <section aria-labelledby={`${base}-title`} className="rounded-[var(--radius-panel)] border border-line bg-surface p-5 sm:p-6">
      <h2 id={`${base}-title`} className="text-sm text-muted">
        Uma nota pelo Razão · CBS e IBS, regime regular
      </h2>
      <p className="mt-3">
        <span className="block text-xs text-muted">{stage.highlight.label}</span>
        <span
          key={stage.id}
          className="tabular mt-1 block animate-[settle_320ms_var(--ease-out-soft)] text-[2.75rem] leading-none font-light tracking-[-0.03em] text-ink motion-reduce:animate-none"
        >
          <span className="mr-1.5 align-top text-lg font-normal text-muted">R$</span>
          {stage.highlight.amount}
        </span>
      </p>

      <div role="tablist" aria-label="Caminho da nota no Razão" className="mt-7 grid grid-cols-2 items-end gap-2.5 sm:grid-cols-4">
        {stages.map((item, index) => {
          const selected = index === active;
          return (
            <button
              key={item.id}
              ref={(element) => {
                tabs.current[index] = element;
              }}
              role="tab"
              id={`${base}-tab-${item.id}`}
              aria-selected={selected}
              aria-controls={`${base}-panel`}
              tabIndex={selected ? 0 : -1}
              onClick={() => choose(index)}
              onKeyDown={(event) => onKeyDown(event, index)}
              className={[
                "group flex min-h-24 flex-col gap-3 justify-between rounded-[1.25rem] p-3.5 text-left",
                "transition-[transform,background-color,color,box-shadow] duration-[260ms] ease-[var(--ease-out-soft)]",
                "motion-reduce:transition-none",
                selected
                  ? "-translate-y-2.5 bg-accent text-on-accent shadow-[0_14px_30px_-12px_oklch(0.89_0.21_128/0.55)]"
                  : "bg-raised text-ink hover:-translate-y-1 hover:bg-raised-strong",
              ].join(" ")}
            >
              <item.Icon aria-hidden="true" strokeWidth={1.75} className="size-5 opacity-80" />
              <span>
                <span className={selected ? "block text-xs font-medium" : "block text-xs text-muted"}>{item.label}</span>
                <span className="mt-0.5 block text-sm font-semibold">{item.value}</span>
              </span>
            </button>
          );
        })}
      </div>

      <div
        role="tabpanel"
        id={`${base}-panel`}
        aria-labelledby={`${base}-tab-${stage.id}`}
        tabIndex={0}
        className="mt-5 grid rounded-[1.25rem] bg-well p-4 sm:p-5"
      >
        {/* Todos os estágios ocupam a mesma célula: o painel tem a altura do maior e a página não pula. */}
        {stages.map((item, index) => (
          <div
            key={index === active ? `active-${item.id}` : item.id}
            aria-hidden={index !== active}
            className={
              index === active
                ? "col-start-1 row-start-1 animate-[settle_320ms_var(--ease-out-soft)] motion-reduce:animate-none"
                : "invisible col-start-1 row-start-1"
            }
          >
            <p className="text-sm font-medium text-ink">{item.title}</p>
            <dl className="mt-2 divide-y divide-line text-sm">
              {item.rows.map(([label, value]) => (
                <div key={label} className="flex items-baseline justify-between gap-4 py-1.5">
                  <dt className="text-muted">{label}</dt>
                  <dd className="tabular text-right text-ink">{value}</dd>
                </div>
              ))}
            </dl>
            <p className="mt-2 text-xs text-muted">Fonte: {item.source}</p>
          </div>
        ))}
      </div>
    </section>
  );
}
