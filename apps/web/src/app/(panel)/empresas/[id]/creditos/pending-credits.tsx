"use client";

import Link from "next/link";
import { useState } from "react";
import { confirmCredits } from "./actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { RecordList, type Column } from "@/components/record-list";
import { EmptyState } from "@/components/ui";
import type { Schemas } from "@/lib/api/client";
import { count, formatDate, formatTaxId, money } from "@/lib/format";
import { documentModel } from "@/lib/labels";
import type { ListView } from "@/lib/list-view";
import { DateField } from "@/components/date-field";

type TaxDocument = Schemas["TaxDocumentView"];
type Props = { companyId: string; view: ListView; documents: TaxDocument[]; period: string; maxPeriod: string; readOnly: boolean };

const columns = (companyId: string): Column<TaxDocument>[] => [
  {
    label: "Nota",
    slot: "title",
    className: "whitespace-nowrap",
    cell: ({ id, model, number }) => (
      <Link href={`/empresas/${companyId}/documentos/${id}`} className="font-medium text-link underline-offset-4 hover:underline">
        {documentModel(model)} {number}
      </Link>
    ),
  },
  {
    label: "Fornecedor",
    slot: "lead",
    cell: ({ counterparty }) => (
      <>
        {counterparty?.name ?? <span className="text-muted">Não informado</span>}
        {counterparty?.taxId && <span className="block font-mono text-xs text-muted">{formatTaxId(counterparty.taxId)}</span>}
      </>
    ),
  },
  { label: "Emitida em", className: "tabular whitespace-nowrap", cell: ({ issuedAt }) => formatDate(issuedAt) },
  { label: "Valor", numeric: true, cell: ({ totalAmount }) => money(totalAmount) },
  { label: "CBS", numeric: true, cell: ({ cbs }) => money(cbs) },
  { label: "IBS", numeric: true, cell: ({ ibsState, ibsCity }) => money(ibsState + ibsCity) },
];

export function PendingCredits({ companyId, view, documents, period, maxPeriod, readOnly }: Props) {
  const { state, action, errors } = useAction(confirmCredits.bind(null, companyId));
  const [selected, setSelected] = useState<ReadonlySet<string>>(new Set());
  // Nota confirmada sai da lista e, com ela, da seleção.
  const chosen = documents.filter((document) => selected.has(document.id));
  const total = chosen.reduce((sum, document) => sum + document.cbs + document.ibsState + document.ibsCity, 0);
  const allSelected = chosen.length === documents.length;

  const toggle = (id: string) =>
    setSelected((current) => {
      const next = new Set(current);
      if (!next.delete(id)) next.add(id);
      return next;
    });

  const selection: Column<TaxDocument> = {
    label: "Seleção",
    slot: "select",
    cell: ({ id, number }) => (
      <input
        type="checkbox"
        name="documentIds"
        value={id}
        aria-label={`Escolher a nota ${number}`}
        checked={selected.has(id)}
        onChange={() => toggle(id)}
        className="size-4 align-middle accent-link"
      />
    ),
  };

  if (documents.length === 0) {
    return (
      <div className="space-y-4">
        <ActionResult state={state} />
        <EmptyState>Nenhuma compra espera confirmação. As próximas aparecem aqui quando você registrar ou importar a nota.</EmptyState>
      </div>
    );
  }
  return (
    <Form action={action} className="space-y-4">
      <RecordList
        view={view}
        items={documents}
        itemKey={({ id }) => id}
        columns={readOnly ? columns(companyId) : [selection, ...columns(companyId)]}
        isSelected={({ id }) => selected.has(id)}
        selectAll={
          !readOnly && (
            <input
              type="checkbox"
              aria-label="Escolher todas as notas desta página"
              checked={allSelected}
              onChange={() => setSelected(new Set(allSelected ? [] : documents.map((document) => document.id)))}
              className="size-4 align-middle accent-link"
            />
          )
        }
      />
      <ActionResult state={state} />
      {!readOnly && (
        <div className="flex flex-wrap items-end gap-4">
          <DateField
            kind="month"
            label="Usar o crédito em"
            name="period"
            error={errors?.period}
            required
            defaultValue={period > maxPeriod ? maxPeriod : period}
            max={maxPeriod}
            className="w-44"
          />
          <SubmitButton pendingLabel="Confirmando…" disabled={chosen.length === 0}>
            Confirmar créditos
          </SubmitButton>
          <p aria-live="polite" className="tabular pb-2 text-sm text-muted">
            {chosen.length === 0 ? "Escolha as notas" : `${count(chosen.length, "nota", "notas")}, ${money(total)} de crédito`}
          </p>
        </div>
      )}
    </Form>
  );
}
