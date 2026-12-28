"use client";

import { requestPaymentSlip, requestStatement } from "./actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Field, Input } from "@/components/ui";
import { DateField } from "@/components/date-field";

export function RequestStatement({ companyId, kind, running }: { companyId: string; kind: "CREDITS" | "DEBITS"; running: boolean }) {
  const { state, action } = useAction(requestStatement.bind(null, companyId, kind));
  return (
    <Form action={action} className="space-y-3">
      <SubmitButton pendingLabel="Pedindo…" variant="secondary" disabled={running}>
        {running ? "A Receita está preparando" : kind === "CREDITS" ? "Buscar compras na Receita" : "Buscar vendas na Receita"}
      </SubmitButton>
      <ActionResult state={state} />
    </Form>
  );
}

export function RequestPaymentSlip({ companyId, period, minPeriod, maxPeriod }: { companyId: string; period: string; minPeriod: string; maxPeriod: string }) {
  const { state, action, errors } = useAction(requestPaymentSlip.bind(null, companyId));
  return (
    <Form action={action} className="space-y-3">
      <div className="flex flex-wrap items-start gap-3">
        <DateField
          kind="month"
          label="Mês da apuração"
          name="period"
          error={errors?.period}
          required
          defaultValue={period}
          min={minPeriod}
          max={maxPeriod}
          className="w-44"
        />
        <Field label="Valor" hint="Em branco, sai o saldo inteiro" error={errors?.amount} className="w-full sm:w-52">
          <Input name="amount" inputMode="decimal" autoComplete="off" />
        </Field>
        <SubmitButton pendingLabel="Pedindo…" className="sm:mt-6">
          Gerar DARF
        </SubmitButton>
      </div>
      <ActionResult state={state} />
    </Form>
  );
}
