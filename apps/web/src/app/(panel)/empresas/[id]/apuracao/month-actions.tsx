"use client";

import { useState } from "react";
import { closeMonth, reopenMonth } from "./actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Button, Card, Field, TextArea } from "@/components/ui";
import { count } from "@/lib/format";

type Props = { companyId: string; period: string; label: string };

export function CloseMonth({ companyId, period, label, pendingCredits }: Props & { pendingCredits: number }) {
  const { state, action } = useAction(closeMonth.bind(null, companyId, period));
  const left = pendingCredits > 0 ? ` ${count(pendingCredits, "compra sem confirmação fica", "compras sem confirmação ficam")} para um mês seguinte.` : "";
  return (
    <Form
      action={action}
      confirmation={`Fechar ${label}? O mês deixa de aceitar notas e lançamentos, e o imposto a pagar é lançado.${left} Dá para reabrir enquanto o mês seguinte não fechar.`}
      className="space-y-3"
    >
      <ActionResult state={state} />
      <SubmitButton pendingLabel="Fechando…">Fechar {label}</SubmitButton>
    </Form>
  );
}

export function ReopenMonth({ companyId, period, label }: Props) {
  const [open, setOpen] = useState(false);
  const { state, action, errors } = useAction(reopenMonth.bind(null, companyId, period));
  if (!open) {
    return (
      <Button variant="secondary" onClick={() => setOpen(true)}>
        Reabrir {label}
      </Button>
    );
  }
  return (
    <Card title={`Reabrir ${label}`}>
      <Form action={action} className="space-y-4">
        <p className="max-w-[75ch] text-sm text-muted">Os lançamentos do fechamento são estornados, e o mês volta a aceitar notas. O fechamento de agora continua no histórico.</p>
        <Field label="Motivo" error={errors?.reason} hint="De 5 a 255 letras">
          <TextArea name="reason" required minLength={5} maxLength={255} autoFocus />
        </Field>
        <ActionResult state={state} />
        <div className="flex gap-2">
          <SubmitButton pendingLabel="Reabrindo…">Reabrir mês</SubmitButton>
          <Button type="button" variant="ghost" onClick={() => setOpen(false)}>
            Voltar
          </Button>
        </div>
      </Form>
    </Card>
  );
}
