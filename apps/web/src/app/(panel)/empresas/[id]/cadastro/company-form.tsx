"use client";

import { updateCompany } from "../../actions";
import { CompanyFields } from "../../company-fields";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Card, Field, Input } from "@/components/ui";
import { formatTaxId } from "@/lib/format";
import type { Schemas } from "@/lib/api/client";

export function CompanyForm({ company, city, readOnly }: { company: Schemas["CompanyInfo"]; city?: string; readOnly: boolean }) {
  const { state, action, errors } = useAction(updateCompany.bind(null, company.id));
  return (
    <Form action={action} className="space-y-6">
      <Card title="Cadastro da empresa">
        <fieldset disabled={readOnly} className="grid gap-4 sm:grid-cols-6">
          <Field label="CNPJ" hint="Não muda: é ele que liga as notas à empresa" className="sm:col-span-2">
            <Input value={formatTaxId(company.taxId)} readOnly className="font-mono" />
          </Field>
          <CompanyFields company={company} city={city} errors={errors} />
        </fieldset>
        {!readOnly && <p className="mt-4 text-sm text-muted">A mudança vale para as próximas notas. O que já foi registrado não é recalculado.</p>}
      </Card>
      <ActionResult state={state} />
      {!readOnly && <SubmitButton pendingLabel="Salvando…">Salvar cadastro</SubmitButton>}
    </Form>
  );
}
