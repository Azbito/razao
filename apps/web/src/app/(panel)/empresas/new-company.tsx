"use client";

import { useState } from "react";
import { createCompany } from "./actions";
import { CompanyFields } from "./company-fields";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Button, Field, Input } from "@/components/ui";

export function NewCompany() {
  const [open, setOpen] = useState(false);
  const { state, action, errors } = useAction(createCompany);

  if (!open) return <Button onClick={() => setOpen(true)}>Nova empresa</Button>;
  return (
    <Form action={action} className="grid gap-4 rounded-card border border-line bg-surface p-5 sm:grid-cols-6">
      <Field label="CNPJ" error={errors?.taxId} hint="Numérico ou alfanumérico" className="sm:col-span-2">
        <Input name="taxId" required placeholder="12.ABC.345/01DE-35" autoComplete="off" autoFocus />
      </Field>
      <CompanyFields errors={errors} />
      <div className="flex flex-col gap-3 sm:col-span-6">
        <ActionResult state={state} />
        <div className="flex gap-2">
          <SubmitButton pendingLabel="Cadastrando…">Cadastrar empresa</SubmitButton>
          <Button type="button" variant="ghost" onClick={() => setOpen(false)}>
            Cancelar
          </Button>
        </div>
      </div>
    </Form>
  );
}
