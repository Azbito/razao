"use client";

import { useState } from "react";
import { cancelServiceInvoice } from "./actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Button, Card, Field, TextArea } from "@/components/ui";
import { Select } from "@/components/select";
import { CANCELLATION_CAUSE } from "@/lib/labels";

export function CancelInvoice({ invoiceId, number, amount }: { invoiceId: string; number: string; amount: string }) {
  const [open, setOpen] = useState(false);
  const { state, action, errors } = useAction(cancelServiceInvoice.bind(null, invoiceId));
  if (!open) {
    return (
      <Button variant="danger" onClick={() => setOpen(true)}>
        Cancelar nota
      </Button>
    );
  }
  return (
    <Card title="Cancelar nota">
      <Form
        action={action}
        confirmation={`Cancelar a NFS-e nº ${number}, de ${amount}? A venda sai da contabilidade e da apuração. Não dá para desfazer.`}
        className="space-y-4"
      >
        <p className="max-w-[75ch] text-sm text-muted">Cada município tem o seu prazo. Se ele já passou, o pedido é recusado aqui e precisa ser feito na prefeitura.</p>
        <Field label="Por que cancelar" error={errors?.cause} className="sm:max-w-xs">
          <Select name="cause" defaultValue="NOT_PROVIDED">
            {Object.entries(CANCELLATION_CAUSE).map(([cause, label]) => (
              <option key={cause} value={cause}>
                {label}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="Explique" error={errors?.reason} hint="De 15 a 255 letras. Vai no pedido">
          <TextArea name="reason" required minLength={15} maxLength={255} autoFocus />
        </Field>
        <ActionResult state={state} />
        <div className="flex gap-2">
          <SubmitButton pendingLabel="Enviando…" variant="danger">
            Cancelar nota
          </SubmitButton>
          <Button type="button" variant="ghost" onClick={() => setOpen(false)}>
            Voltar
          </Button>
        </div>
      </Form>
    </Card>
  );
}
