"use client";

import { useState } from "react";
import { cancelDocument, undoCredit } from "./actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Button, Card, Field, LinkButton, TextArea } from "@/components/ui";
import type { Schemas } from "@/lib/api/client";

type Props = {
  documentId: string;
  number: string;
  total: string;
  canCancel: boolean;
  credit: Schemas["TaxDocumentViewCredit"] | null;
  creditsHref: string;
};

export function DocumentActions({ documentId, number, total, canCancel, credit, creditsHref }: Props) {
  const [cancelling, setCancelling] = useState(false);
  const cancel = useAction(cancelDocument.bind(null, documentId));
  const undo = useAction(undoCredit.bind(null, documentId));

  if (cancelling) {
    return (
      <Card title="Cancelar documento">
        <Form action={cancel.action} className="space-y-4">
          <p className="max-w-[75ch] text-sm text-muted">
            O nº {number}, de {total}, sai da apuração e o lançamento é estornado. Ele continua na lista, como cancelado. Não dá para desfazer: se for engano, registre de novo.
          </p>
          <Field label="Motivo" error={cancel.errors?.reason} hint="De 5 a 255 letras">
            <TextArea name="reason" required minLength={5} maxLength={255} autoFocus />
          </Field>
          <ActionResult state={cancel.state} />
          <div className="flex gap-2">
            <SubmitButton pendingLabel="Cancelando…" variant="danger">
              Cancelar documento
            </SubmitButton>
            <Button type="button" variant="ghost" onClick={() => setCancelling(false)}>
              Voltar
            </Button>
          </div>
        </Form>
      </Card>
    );
  }
  return (
    <div className="space-y-3">
      <ActionResult state={undo.state} />
      <div className="flex flex-wrap gap-3">
        {credit?.status === "PENDING" && (
          <LinkButton href={creditsHref} variant="secondary">
            Confirmar crédito
          </LinkButton>
        )}
        {credit?.status === "CONFIRMED" && (
          <Form action={undo.action} confirmation="Desfazer a confirmação? O crédito sai da apuração do mês e volta para a lista de espera.">
            <SubmitButton pendingLabel="Desfazendo…" variant="secondary">
              Desfazer confirmação do crédito
            </SubmitButton>
          </Form>
        )}
        {canCancel && (
          <Button variant="danger" onClick={() => setCancelling(true)}>
            Cancelar documento
          </Button>
        )}
      </div>
    </div>
  );
}
