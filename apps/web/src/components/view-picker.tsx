"use client";

import { LayoutGrid, Table2 } from "lucide-react";
import { useFormStatus } from "react-dom";
import { saveListView } from "@/app/list-view-actions";
import { ListView, parseListView } from "@/lib/list-view";
import { cx } from "./ui";

const options = [
  { value: ListView.TABLE, label: "Grade", Icon: Table2 },
  { value: ListView.CARDS, label: "Cards", Icon: LayoutGrid },
];

/** Grade ou cards. A escolha vale para todas as listas e fica guardada no navegador. */
export function ViewPicker({ view }: { view: ListView }) {
  return (
    <form action={saveListView} className="ml-auto">
      <Options view={view} />
    </form>
  );
}

function Options({ view }: { view: ListView }) {
  const { data } = useFormStatus();
  // Enquanto a lista nova não chega, a opção clicada já aparece marcada.
  const current = data ? parseListView(data.get("view")) : view;
  return (
    <div role="group" aria-label="Visão da lista" className="flex w-fit gap-1 rounded-full bg-well p-1 text-sm">
      {options.map(({ value, label, Icon }) => (
        <button
          key={value}
          name="view"
          value={value}
          aria-pressed={value === current}
          className={cx(
            "inline-flex items-center gap-1.5 rounded-full px-3.5 py-1.5 transition-colors duration-200",
            value === current ? "bg-raised font-semibold text-ink" : "text-muted hover:text-ink",
          )}
        >
          <Icon aria-hidden className="size-4" strokeWidth={1.75} />
          {label}
        </button>
      ))}
    </div>
  );
}
