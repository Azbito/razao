"use client";

import { useState } from "react";
import { X } from "lucide-react";
import { saveRates } from "./actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Button, Field, Input } from "@/components/ui";
import { Select } from "@/components/select";
import type { Schemas } from "@/lib/api/client";
import { decimalInput } from "@/lib/form-data";
import { monthLabel, percent } from "@/lib/format";
import { activityLabel, SIMPLIFIED_ACTIVITIES } from "@/lib/labels";

type Rate = Schemas["SimplifiedTaxRate"];
type Line = { key: number; rate: Partial<Rate> };
type Props = { companyId: string; period: string; rates: Rate[]; suggestedActivities: string[]; readOnly: boolean };

function initialLines(rates: Rate[], suggestedActivities: string[]): Line[] {
  if (rates.length > 0) return rates.map((rate, key) => ({ key, rate }));
  const activities = suggestedActivities.length > 0 ? suggestedActivities : ["01"];
  return activities.map((activityCode, key) => ({ key, rate: { activityCode } }));
}

export function MonthRates({ companyId, period, rates, suggestedActivities, readOnly }: Props) {
  const [editing, setEditing] = useState(false);
  const { state, action, errors } = useAction(saveRates.bind(null, companyId, period));
  const [lines, setLines] = useState(() => initialLines(rates, suggestedActivities));
  const label = monthLabel(period);

  return (
    <li className="px-5 py-4">
      <div className="flex flex-wrap items-start justify-between gap-x-6 gap-y-2">
        <h3 className="w-44 text-sm font-semibold">{label}</h3>
        <div className="min-w-0 flex-1 text-sm">
          {rates.length === 0 ? (
            <p className="text-muted">Sem alíquota informada</p>
          ) : (
            <ul className="space-y-1">
              {rates.map((rate) => (
                <li key={rate.activityCode} className="tabular">
                  <span className="text-muted">{activityLabel(rate.activityCode)}:</span> {percent(rate.totalRate)}
                  <span className="text-muted">
                    , com CBS de {percent(rate.cbsRate)} e IBS de {percent(rate.ibsRate)}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </div>
        {!readOnly && !editing && (
          <button type="button" onClick={() => setEditing(true)} aria-label={`Informar alíquotas de ${label}`} className="text-sm font-medium text-link underline-offset-4 hover:underline">
            {rates.length === 0 ? "Informar" : "Mudar"}
          </button>
        )}
      </div>

      {editing && (
        <Form action={action} className="mt-4 space-y-4">
          {lines.map((line, index) => (
            <div key={line.key} className="grid items-start gap-3 sm:grid-cols-[minmax(0,1fr)_7rem_7rem_7rem_auto]">
              <Field label="Atividade" error={errors?.[`rates[${index}].activityCode`]}>
                <Select name={`rates.${index}.activityCode`} defaultValue={line.rate.activityCode}>
                  {SIMPLIFIED_ACTIVITIES.map((activity) => (
                    <option key={activity.code} value={activity.code}>
                      {activity.code}, {activity.label}
                    </option>
                  ))}
                </Select>
              </Field>
              <RateInput index={index} field="totalRate" label="Efetiva (%)" value={line.rate.totalRate} errors={errors} />
              <RateInput index={index} field="cbsRate" label="Parte da CBS" value={line.rate.cbsRate} errors={errors} />
              <RateInput index={index} field="ibsRate" label="Parte do IBS" value={line.rate.ibsRate} errors={errors} />
              <Button
                type="button"
                variant="ghost"
                aria-label={`Remover atividade ${index + 1}`}
                className="justify-self-start sm:mt-6"
                disabled={lines.length === 1}
                onClick={() => setLines((current) => current.filter((other) => other.key !== line.key))}
              >
                <X aria-hidden className="size-4" />
              </Button>
            </div>
          ))}
          <ActionResult state={state} />
          <div className="flex flex-wrap gap-2">
            <SubmitButton pendingLabel="Salvando…">Salvar alíquotas</SubmitButton>
            <Button
              type="button"
              variant="secondary"
              onClick={() => setLines((current) => [...current, { key: Math.max(...current.map((line) => line.key)) + 1, rate: {} }])}
            >
              Adicionar atividade
            </Button>
            <Button type="button" variant="ghost" onClick={() => setEditing(false)}>
              Fechar
            </Button>
          </div>
        </Form>
      )}
    </li>
  );
}

type RateInputProps = { index: number; field: "totalRate" | "cbsRate" | "ibsRate"; label: string; value?: number; errors?: Record<string, string> };

function RateInput({ index, field, label, value, errors }: RateInputProps) {
  const path = `rates[${index}]`;
  const error = errors?.[`${path}.${field}`] ?? (field === "totalRate" ? errors?.[`${path}.partsWithinTotal`] : undefined);
  return (
    <Field label={label} error={error}>
      <Input name={`rates.${index}.${field}`} required inputMode="decimal" autoComplete="off" className="tabular text-right" defaultValue={decimalInput(value)} />
    </Field>
  );
}
