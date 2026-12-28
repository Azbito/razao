"use client";

import { useState } from "react";
import { X } from "lucide-react";
import { postEntry } from "../actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Button, Card, Field, Input, cx } from "@/components/ui";
import { Select } from "@/components/select";
import type { Schemas } from "@/lib/api/client";
import { parseDecimal } from "@/lib/form-data";
import { money } from "@/lib/format";
import { DateField } from "@/components/date-field";

type Account = Schemas["AccountView"];
type Line = { key: number; side: string; amount: string };

const CATEGORIES: { code: Account["category"]; label: string }[] = [
  { code: "ASSET", label: "Ativo" },
  { code: "LIABILITY", label: "Passivo" },
  { code: "EQUITY", label: "Patrimônio líquido" },
  { code: "REVENUE", label: "Receitas" },
  { code: "EXPENSE", label: "Despesas" },
];

/** Soma em centavos: 0,1 + 0,2 em ponto flutuante acusaria uma diferença que não existe. */
function totalCents(lines: Line[], side: string) {
  return lines
    .filter((line) => line.side === side)
    .map((line) => Math.round(parseDecimal(line.amount) * 100))
    .filter((cents) => !Number.isNaN(cents))
    .reduce((sum, cents) => sum + cents, 0);
}

export function EntryForm({ companyId, today, accounts }: { companyId: string; today: string; accounts: Account[] }) {
  const { state, action, errors } = useAction(postEntry.bind(null, companyId));
  const [lines, setLines] = useState<Line[]>([
    { key: 0, side: "D", amount: "" },
    { key: 1, side: "C", amount: "" },
  ]);
  const debits = totalCents(lines, "D");
  const credits = totalCents(lines, "C");
  const difference = Math.abs(debits - credits);

  const change = (key: number, values: Partial<Line>) =>
    setLines((current) => current.map((line) => (line.key === key ? { ...line, ...values } : line)));

  return (
    <Form action={action} className="space-y-6">
      <Card title="Lançamento">
        <div className="grid gap-4 sm:grid-cols-[10rem_1fr]">
          <DateField label="Data" name="postedOn" error={errors?.postedOn} required defaultValue={today} max={today} />
          <Field label="Histórico" error={errors?.memo}>
            <Input name="memo" required maxLength={500} autoComplete="off" />
          </Field>
        </div>
      </Card>

      <Card
        title="Partidas"
        actions={
          <Button
            type="button"
            variant="secondary"
            onClick={() =>
              setLines((current) => [
                ...current,
                { key: Math.max(...current.map((line) => line.key)) + 1, side: debits > credits ? "C" : "D", amount: "" },
              ])
            }
          >
            Adicionar partida
          </Button>
        }
      >
        <div className="space-y-4">
          {lines.map((line, index) => (
            <div key={line.key} className="grid items-start gap-3 sm:grid-cols-[8rem_1fr_10rem_auto]">
              <Field label="Lado">
                <Select name={`lines.${index}.side`} value={line.side} onValueChange={(next) => change(line.key, { side: next })}>
                  <option value="D">Débito</option>
                  <option value="C">Crédito</option>
                </Select>
              </Field>
              <Field label="Conta" error={errors?.[`lines[${index}].account`]}>
                <Select name={`lines.${index}.account`} required defaultValue="">
                  <option value="" disabled>
                    Escolha a conta
                  </option>
                  {CATEGORIES.map((category) => (
                    <optgroup key={category.code} label={category.label}>
                      {accounts
                        .filter((account) => account.category === category.code)
                        .map((account) => (
                          <option key={account.code} value={account.code}>
                            {account.code} {account.name}
                          </option>
                        ))}
                    </optgroup>
                  ))}
                </Select>
              </Field>
              <Field label="Valor" error={errors?.[`lines[${index}].amount`]}>
                <Input
                  name={`lines.${index}.amount`}
                  required
                  inputMode="decimal"
                  autoComplete="off"
                  className="tabular text-right"
                  value={line.amount}
                  onChange={(event) => change(line.key, { amount: event.target.value })}
                />
              </Field>
              <Button
                type="button"
                variant="ghost"
                className="justify-self-start sm:mt-6"
                aria-label={`Remover partida ${index + 1}`}
                disabled={lines.length <= 2}
                onClick={() => setLines((current) => current.filter((other) => other.key !== line.key))}
              >
                <X aria-hidden className="size-4" />
              </Button>
            </div>
          ))}
        </div>
        <dl aria-live="polite" className="mt-5 flex flex-wrap gap-x-8 gap-y-2 border-t border-line pt-4 text-sm">
          <Total label="Débitos" cents={debits} />
          <Total label="Créditos" cents={credits} />
          <Total label="Diferença" cents={difference} alert={difference > 0} />
        </dl>
      </Card>

      <ActionResult state={state} />
      <SubmitButton pendingLabel="Registrando…">Registrar lançamento</SubmitButton>
    </Form>
  );
}

function Total({ label, cents, alert }: { label: string; cents: number; alert?: boolean }) {
  return (
    <div className="flex gap-2">
      <dt className="text-muted">{label}</dt>
      <dd className={cx("tabular font-semibold", alert && "text-danger")}>{money(cents / 100)}</dd>
    </div>
  );
}
