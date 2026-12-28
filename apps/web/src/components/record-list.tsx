import type { ReactNode } from "react";
import { ListView } from "@/lib/list-view";
import { cx, HiddenHeader, Table } from "./ui";

/** Lugar da coluna no card. Sem lugar marcado, ela vira uma linha de rótulo e valor. */
type Slot = "select" | "title" | "lead" | "status" | "actions";

export type Column<T> = {
  label: string;
  cell: (item: T) => ReactNode;
  slot?: Slot;
  /** Valor: à direita, com os algarismos alinhados. */
  numeric?: boolean;
  /** Código: letra de largura fixa. */
  mono?: boolean;
  /** Só na grade, para quebra de linha e largura da coluna. */
  className?: string;
};

type Props<T> = {
  view: ListView;
  items: readonly T[];
  itemKey: (item: T) => string;
  columns: readonly Column<T>[];
  /** Cabeçalho da coluna de seleção: escolhe todos os itens. */
  selectAll?: ReactNode;
  isSelected?: (item: T) => boolean;
};

/** Uma lista de registros em grade ou em cards. As duas saem das mesmas colunas, então mostram os mesmos dados. */
export function RecordList<T>({ view, ...props }: Props<T>) {
  return view === ListView.CARDS ? <CardList {...props} /> : <TableList {...props} />;
}

function TableList<T>({ items, itemKey, columns, selectAll, isSelected }: Omit<Props<T>, "view">) {
  return (
    <Table>
      <thead>
        <tr>
          {columns.map(({ label, slot, numeric, className }) =>
            slot === "select" ? (
              <th key={label} className="w-10">
                {selectAll}
              </th>
            ) : slot === "actions" ? (
              <HiddenHeader key={label}>{label}</HiddenHeader>
            ) : (
              <th key={label} className={cx(numeric && "text-right", className)}>
                {label}
              </th>
            ),
          )}
        </tr>
      </thead>
      <tbody>
        {items.map((item) => (
          <tr key={itemKey(item)} className={isSelected?.(item) ? "bg-well" : undefined}>
            {columns.map(({ label, cell, slot, numeric, mono, className }) => (
              <td
                key={label}
                className={cx(numeric && "tabular text-right", mono && "font-mono text-xs whitespace-nowrap", slot === "actions" && "text-right whitespace-nowrap", className)}
              >
                {slot === "status" ? <div className="flex flex-col items-start gap-1">{cell(item)}</div> : cell(item)}
              </td>
            ))}
          </tr>
        ))}
      </tbody>
    </Table>
  );
}

function CardList<T>({ items, itemKey, columns, selectAll, isSelected }: Omit<Props<T>, "view">) {
  const inSlot = (slot: Slot) => columns.filter((column) => column.slot === slot);
  const [select, title, lead, status, actions] = [inSlot("select"), inSlot("title"), inSlot("lead"), inSlot("status"), inSlot("actions")];
  const rows = columns.filter((column) => column.slot === undefined);
  // Com caixa de seleção o card não abre no clique: errar a caixa por pouco tiraria a pessoa da tela.
  const opens = select.length === 0;
  return (
    <div className="space-y-4">
      {selectAll && <label className="flex w-fit items-center gap-2 text-sm">{selectAll} Escolher todas</label>}
      <ul className="grid grid-cols-[repeat(auto-fill,minmax(min(100%,18rem),1fr))] gap-6">
        {items.map((item) => (
          <li
            key={itemKey(item)}
            className={cx(
              "relative flex min-w-0 flex-col gap-4 rounded-card border p-5 text-sm transition-colors duration-200",
              isSelected?.(item) ? "border-line-strong bg-well" : "border-line bg-surface",
              opens && "has-[[data-title]_a]:hover:border-line-strong",
            )}
          >
            <div className="flex items-start gap-3">
              {select.map(({ label, cell }) => (
                <span key={label}>{cell(item)}</span>
              ))}
              <div data-title className={cx("min-w-0 flex-1 break-words", opens && "[&_a]:after:absolute [&_a]:after:inset-0 [&_a]:after:rounded-card")}>
                {title.map(({ label, cell }) => (
                  <div key={label}>{cell(item)}</div>
                ))}
              </div>
              {status.map(({ label, cell }) => (
                <div key={label} className="flex shrink-0 flex-col items-end gap-1">
                  {cell(item)}
                </div>
              ))}
            </div>
            {lead.map(({ label, cell }) => (
              <div key={label} className="break-words">
                {cell(item)}
              </div>
            ))}
            {rows.length > 0 && (
              <dl className="mt-auto space-y-1.5 border-t border-line pt-4">
                {rows.map(({ label, cell, mono }) => (
                  <div key={label} className="flex items-baseline justify-between gap-4">
                    <dt className="shrink-0 text-muted">{label}</dt>
                    <dd className={cx("tabular min-w-0 text-right break-words", mono && "font-mono text-xs")}>{cell(item)}</dd>
                  </div>
                ))}
              </dl>
            )}
            {actions.map(({ label, cell }) => {
              const content = cell(item);
              // Fica por cima do link que cobre o card.
              return content ? (
                <div key={label} className="relative z-10 flex justify-end">
                  {content}
                </div>
              ) : null;
            })}
          </li>
        ))}
      </ul>
    </div>
  );
}
