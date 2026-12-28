"use client";

import { useState } from "react";
import { cancelInvoice, correctInvoice } from "./actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Button, Card, Field, TextArea } from "@/components/ui";

type Panel = "correction" | "cancellation" | null;

/** Cancelar e corrigir uma nota autorizada. Os dois vão para a SEFAZ e não têm volta. */
export function InvoiceEvents({ invoiceId, number, total }: { invoiceId: string; number: number; total: string }) {
  const [panel, setPanel] = useState<Panel>(null);
  const close = () => setPanel(null);
  if (panel === "correction") return <CorrectionForm invoiceId={invoiceId} onClose={close} />;
  if (panel === "cancellation") return <CancellationForm invoiceId={invoiceId} number={number} total={total} onClose={close} />;
  return (
    <div className="flex flex-wrap gap-3">
      <Button variant="secondary" onClick={() => setPanel("correction")}>
        Escrever carta de correção
      </Button>
      <Button variant="danger" onClick={() => setPanel("cancellation")}>
        Cancelar nota
      </Button>
    </div>
  );
}

function CorrectionForm({ invoiceId, onClose }: { invoiceId: string; onClose: () => void }) {
  const { state, action, errors } = useAction(correctInvoice.bind(null, invoiceId));
  return (
    <Card title="Carta de correção">
      <Form action={action} className="space-y-4">
        <p className="max-w-[75ch] text-sm text-muted">
          Serve para erro de texto, como endereço ou descrição. Valor, imposto, quantidade, cliente e data não se corrigem por carta. A última carta substitui as
          anteriores: escreva nela tudo o que muda.
        </p>
        <Field label="Correção" error={errors?.text} hint="De 15 a 1.000 letras">
          <TextArea name="text" required minLength={15} maxLength={1000} autoFocus />
        </Field>
        <ActionResult state={state} />
        <div className="flex gap-2">
          <SubmitButton pendingLabel="Enviando à SEFAZ…">Enviar carta de correção</SubmitButton>
          <Button type="button" variant="ghost" onClick={onClose}>
            Voltar
          </Button>
        </div>
      </Form>
    </Card>
  );
}

function CancellationForm({ invoiceId, number, total, onClose }: { invoiceId: string; number: number; total: string; onClose: () => void }) {
  const { state, action, errors } = useAction(cancelInvoice.bind(null, invoiceId));
  return (
    <Card title="Cancelar nota">
      <Form
        action={action}
        confirmation={`Cancelar a NF-e nº ${number}, de ${total}? A venda sai da contabilidade e da apuração. Não dá para desfazer.`}
        className="space-y-4"
      >
        <p className="max-w-[75ch] text-sm text-muted">
          Só vale se a mercadoria ainda não saiu. O prazo comum é de 24 horas depois da autorização; passou disso, a SEFAZ recusa.
        </p>
        <Field label="Motivo do cancelamento" error={errors?.reason} hint="De 15 a 255 letras. Vai para a SEFAZ">
          <TextArea name="reason" required minLength={15} maxLength={255} autoFocus />
        </Field>
        <ActionResult state={state} />
        <div className="flex gap-2">
          <SubmitButton pendingLabel="Enviando à SEFAZ…" variant="danger">
            Cancelar nota
          </SubmitButton>
          <Button type="button" variant="ghost" onClick={onClose}>
            Voltar
          </Button>
        </div>
      </Form>
    </Card>
  );
}
