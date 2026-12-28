"use client";

import Link from "next/link";
import { useState } from "react";
import { saveService } from "./actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Card, Field, Input, TextArea } from "@/components/ui";
import { Select } from "@/components/select";
import { ClassificationField, OfficialCodeField } from "@/components/official-codes";
import type { Schemas } from "@/lib/api/client";
import { decimalInput } from "@/lib/form-data";
import { formatServiceCode } from "@/lib/format";
import { ISS_DUE_AT, SERVICE_ACTIVITIES } from "@/lib/labels";

type Service = Schemas["ServiceProfileView"];
type Listed = Schemas["ServiceCatalogServiceDetail"];

type Props = { id: string | null; listed: Listed; current?: Service; readOnly: boolean };

export function ServiceForm({ id, listed, current, readOnly }: Props) {
  const { state, action, errors } = useAction(saveService.bind(null, id));
  // Trocado o serviço da lista, os códigos do anterior não servem mais.
  const kept = current?.serviceListCode === listed.code ? current : undefined;
  const change = id ? `/servicos/${id}?change=1` : "/servicos/novo";

  return (
    <Form action={action} className="space-y-6">
      <fieldset disabled={readOnly} className="space-y-6">
        <Card
          title={`${formatServiceCode(listed.code)} da lista nacional`}
          actions={
            !readOnly && (
              <Link href={change} className="text-sm font-medium text-link underline-offset-4 hover:underline">
                Trocar
              </Link>
            )
          }
        >
          <input type="hidden" name="serviceListCode" value={listed.code} />
          <p className="max-w-[75ch] text-sm">{listed.name}</p>
          <p className="mt-1 text-xs text-muted">ISS devido no {ISS_DUE_AT[listed.taxedAt]}.</p>
          {errors?.serviceListCode && <p className="mt-2 text-xs text-danger">{errors.serviceListCode}</p>}
        </Card>

        <Card title="Na nota">
          <div className="grid gap-4 sm:grid-cols-6">
            <Field label="Nome do serviço" error={errors?.name} hint="Só para você achar na hora de emitir" className="sm:col-span-4">
              <Input name="name" required maxLength={80} defaultValue={current?.name} placeholder="Manutenção de sistema, mensal" />
            </Field>
            <Field label="ISS do município (%)" error={errors?.issRate} hint="De 0 a 5" className="sm:col-span-2">
              <Input name="issRate" required inputMode="decimal" defaultValue={decimalInput(current?.issRate)} />
            </Field>
            <Field label="Descrição" error={errors?.description} hint="Sai na nota. Dá para mudar em cada emissão" className="sm:col-span-6">
              <TextArea name="description" required maxLength={2000} defaultValue={current?.description} />
            </Field>
          </div>
        </Card>

        <Card title="Códigos e tributos">
          <div className="grid gap-4 sm:grid-cols-6">
            <CodeField label="NBS" name="serviceCode" length={9} options={listed.serviceCodes} current={kept?.serviceCode} error={errors?.serviceCode} />
            <CodeField
              label="Onde a operação acontece (cIndOp)"
              name="operationIndicator"
              length={6}
              options={listed.indicators}
              current={kept?.operationIndicator}
              error={errors?.operationIndicator}
              hint="Define o município da CBS e do IBS"
            />
            <CodeField
              label="Classificação da CBS e do IBS (cClassTrib)"
              name="taxClassification"
              length={6}
              options={listed.classifications}
              current={kept?.taxClassification}
              fallback="000001"
              error={errors?.taxClassification}
              hint="000001: tributação integral"
            />
            <Field label="Atividade do Simples" error={errors?.activityCode} hint="Usada quando a empresa é do Simples" className="sm:col-span-4">
              <Select name="activityCode" defaultValue={kept?.activityCode ?? listed.activities[0] ?? ""}>
                <option value="">Nenhuma</option>
                {SERVICE_ACTIVITIES.map((activity) => (
                  <option key={activity.code} value={activity.code}>
                    {activity.code}, {activity.label}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label="Código do município" error={errors?.cityServiceCode} hint="3 dígitos, se a prefeitura usa" className="sm:col-span-2">
              <Input name="cityServiceCode" inputMode="numeric" pattern="\d{3}" title="3 dígitos" defaultValue={kept?.cityServiceCode} autoComplete="off" />
            </Field>
          </div>
        </Card>
      </fieldset>

      <ActionResult state={state} />
      {!readOnly && <SubmitButton pendingLabel="Salvando…">{id ? "Salvar serviço" : "Cadastrar serviço"}</SubmitButton>}
    </Form>
  );
}

const OTHER = "other";

type CodeFieldProps = {
  label: string;
  name: string;
  length: number;
  options: Schemas["ServiceCatalogChoice"][];
  current?: string;
  fallback?: string;
  error?: string;
  hint?: string;
};

/** Os códigos que a tabela da Receita sugere para o serviço. Ela admite outros, então dá para escrever um. */
function CodeField({ label, name, length, options, current, fallback, error, hint }: CodeFieldProps) {
  const initial = current ?? options[0]?.code ?? fallback ?? "";
  const [choice, setChoice] = useState(options.some((option) => option.code === initial) ? initial : OTHER);
  const listed = options.length > 0;
  const typed = options.some((option) => option.code === initial) ? "" : initial;
  return (
    <>
      {listed && (
        <Field label={label} error={choice === OTHER ? undefined : error} hint={hint} className="sm:col-span-6">
          <Select name={choice === OTHER ? undefined : name} value={choice} onValueChange={(next) => setChoice(next)}>
            {options.map((option) => (
              <option key={option.code} value={option.code}>
                {option.code}, {option.name}
              </option>
            ))}
            <option value={OTHER}>Outro código</option>
          </Select>
        </Field>
      )}
      {choice === OTHER && name === "taxClassification" && (
        <ClassificationField label={listed ? `Outro código de ${label}` : label} name={name} defaultValue={typed} error={error} hint={hint} className="sm:col-span-6" />
      )}
      {choice === OTHER && name === "serviceCode" && (
        <OfficialCodeField label={listed ? `Outro código de ${label}` : label} length={9} name={name} required defaultValue={typed} error={error} fieldClassName="sm:col-span-6" />
      )}
      {choice === OTHER && name === "operationIndicator" && (
        <Field label={listed ? `Outro código de ${label}` : label} error={error} hint={listed ? `${length} dígitos` : (hint ?? `${length} dígitos`)} className="sm:col-span-3">
          <Input
            name={name}
            required
            inputMode="numeric"
            pattern={`\\d{${length}}`}
            title={`${length} dígitos`}
            defaultValue={typed}
            autoComplete="off"
          />
        </Field>
      )}
    </>
  );
}
