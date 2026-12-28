"use client";

import { useState } from "react";
import { reverseEntry } from "./actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Button, Field, Input } from "@/components/ui";
import { DateField } from "@/components/date-field";

/** Só lançamento manual. O que veio de nota, crédito ou fechamento é desfeito na origem, e o estorno sai junto. */
export function ReverseEntry({ entryId, today }: { entryId: string; today: string }) {
  const [open, setOpen] = useState(false);
  const { state, action, errors } = useAction(reverseEntry.bind(null, entryId));

  if (state?.ok) {
    return (
      <div className="border-t border-line px-4 py-3">
        <ActionResult state={state} />
      </div>
    );
  }
  if (!open) {
    return (
      <div className="border-t border-line px-4 py-2 text-right">
        <button type="button" onClick={() => setOpen(true)} className="text-xs font-medium text-muted underline-offset-4 hover:text-ink hover:underline">
          Estornar
        </button>
      </div>
    );
  }
  return (
    <Form action={action} className="space-y-3 border-t border-line bg-well px-4 py-4">
      <p className="max-w-[75ch] text-sm text-muted">O estorno cria um lançamento com débitos e créditos invertidos. Este continua no histórico.</p>
      <div className="grid gap-4 sm:grid-cols-[10rem_1fr]">
        <DateField label="Data do estorno" name="postedOn" error={errors?.postedOn} required defaultValue={today} max={today} />
        <Field label="Motivo" error={errors?.reason}>
          <Input name="reason" required maxLength={400} autoFocus autoComplete="off" />
        </Field>
      </div>
      <ActionResult state={state} />
      <div className="flex gap-2">
        <SubmitButton pendingLabel="Estornando…">Estornar lançamento</SubmitButton>
        <Button type="button" variant="ghost" onClick={() => setOpen(false)}>
          Cancelar
        </Button>
      </div>
    </Form>
  );
}
