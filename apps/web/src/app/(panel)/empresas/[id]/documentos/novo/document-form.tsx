"use client";

import { useState } from "react";
import { X } from "lucide-react";
import { registerDocument } from "./actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Button, Card, Checkbox, Field, Input } from "@/components/ui";
import { Select } from "@/components/select";
import { ClassificationField, OfficialCodeField } from "@/components/official-codes";
import { NOT_TAXED_ACTIVITY, SIMPLIFIED_ACTIVITIES } from "@/lib/labels";
import { DateField } from "@/components/date-field";

type Errors = Record<string, string> | undefined;

export function DocumentForm({ companyId, simplified }: { companyId: string; simplified: boolean }) {
  const { state, action, errors } = useAction(registerDocument.bind(null, companyId));
  const [type, setType] = useState("PURCHASE");
  const [model, setModel] = useState("55");
  const [lines, setLines] = useState([0]);
  const purchase = type === "PURCHASE";
  const service = model === "91";

  return (
    <Form action={action} className="space-y-6">
      <Card title="Documento">
        <div className="grid gap-4 sm:grid-cols-6">
          <Field label="Operação" className="sm:col-span-2">
            <Select name="type" value={type} onValueChange={(next) => setType(next)}>
              <option value="PURCHASE">Compra</option>
              <option value="SALE">Venda</option>
            </Select>
          </Field>
          <Field label="Modelo" className="sm:col-span-2">
            <Select name="model" value={model} onValueChange={(next) => setModel(next)}>
              <option value="55">NF-e (55)</option>
              <option value="65">NFC-e (65)</option>
              <option value="91">Nota de serviço (NFS-e)</option>
            </Select>
          </Field>
          <DateField kind="datetime" label="Emitido em" name="issuedAt" error={errors?.issuedAt} hint="Horário de Brasília" required className="sm:col-span-2" />
          <Field label="Número" error={errors?.number} className="sm:col-span-2">
            <Input name="number" required maxLength={20} autoComplete="off" />
          </Field>
          <Field label="Série" error={errors?.series}>
            <Input name="series" maxLength={5} autoComplete="off" />
          </Field>
          <Field
            label="Chave de acesso"
            error={errors?.accessKey}
            hint={service ? "Opcional, 50 caracteres" : "Opcional, 44 caracteres. Com ela o fornecedor já vem preenchido"}
            className="sm:col-span-3"
          >
            <Input name="accessKey" autoComplete="off" className="font-mono" />
          </Field>
          <Field
            label={purchase ? "CNPJ ou CPF do fornecedor" : "CNPJ ou CPF do cliente"}
            error={errors?.["counterparty.taxId"] ?? errors?.counterparty}
            hint={purchase ? "Obrigatório sem a chave de acesso" : undefined}
            className="sm:col-span-2"
          >
            <Input name="partyTaxId" autoComplete="off" />
          </Field>
          <Field label={purchase ? "Nome do fornecedor" : "Nome do cliente"} error={errors?.["counterparty.name"]} className="sm:col-span-4">
            <Input name="partyName" maxLength={150} autoComplete="off" />
          </Field>
          {service && (
            <>
              <DateField label="Data do serviço" name="competence" error={errors?.competence} hint="Vazio: a da emissão. Define o mês" className="sm:col-span-2" />
              <Field
                label="Tributos federais retidos"
                error={errors?.federalWithheld}
                hint="IRRF, INSS, PIS, COFINS e CSLL, somados"
                className="sm:col-span-2"
              >
                <Input name="federalWithheld" inputMode="decimal" autoComplete="off" />
              </Field>
              <Checkbox
                name="issWithheld"
                label="ISS retido"
                hint={purchase ? "A empresa desconta do fornecedor e recolhe" : "O cliente desconta do pagamento e recolhe"}
                className="self-center sm:col-span-2"
              />
            </>
          )}
          {!service && (
            <>
              <Field label="IPI da nota" error={errors?.ipi} hint="Soma no total" className="sm:col-span-2">
                <Input name="ipi" inputMode="decimal" autoComplete="off" />
              </Field>
              <Field label="ICMS-ST da nota" error={errors?.icmsSt} hint="Soma no total" className="sm:col-span-2">
                <Input name="icmsSt" inputMode="decimal" autoComplete="off" />
              </Field>
            </>
          )}
          {purchase && !simplified && (
            <Checkbox name="noCredit" label="Esta compra não dá crédito" hint="Uso pessoal ou outra vedação da lei" className="self-center sm:col-span-2" />
          )}
        </div>
      </Card>

      <Card
        title="Itens"
        actions={
          <Button type="button" variant="secondary" onClick={() => setLines((current) => [...current, Math.max(...current) + 1])}>
            Adicionar item
          </Button>
        }
      >
        <div className="divide-y divide-line">
          {lines.map((key, index) => (
            <ItemFields
              // Trocar o modelo troca o tipo do item: nota de serviço só tem serviço.
              key={`${key}/${service}`}
              index={index}
              onlyService={service}
              activity={simplified && !purchase}
              errors={errors}
              onRemove={lines.length > 1 ? () => setLines((current) => current.filter((line) => line !== key)) : undefined}
            />
          ))}
        </div>
      </Card>

      <ActionResult state={state} />
      <SubmitButton pendingLabel="Calculando tributos…">Registrar documento</SubmitButton>
    </Form>
  );
}

type ItemProps = { index: number; onlyService: boolean; activity: boolean; errors: Errors; onRemove?: () => void };

function ItemFields({ index, onlyService, activity, errors, onRemove }: ItemProps) {
  const [nature, setNature] = useState(onlyService ? "service" : "goods");
  const service = nature === "service";
  const [taxSituation, setTaxSituation] = useState("000");
  const name = (field: string) => `items.${index}.${field}`;
  const error = (field: string) => errors?.[`items[${index}].${field}`];

  return (
    <fieldset className="py-5 first:pt-0 last:pb-0">
      <legend className="sr-only">Item {index + 1}</legend>
      <div className="grid gap-4 sm:grid-cols-12">
        <Field label="Descrição" error={error("description")} className="sm:col-span-5">
          <Input name={name("description")} required maxLength={500} autoComplete="off" />
        </Field>
        <Field label="Tipo" className="sm:col-span-3">
          <Select name={name("nature")} value={nature} onValueChange={(next) => setNature(next)}>
            {!onlyService && <option value="goods">Mercadoria (NCM)</option>}
            <option value="service">Serviço (NBS)</option>
          </Select>
        </Field>
        <OfficialCodeField
          label={service ? "NBS" : "NCM"}
          length={service ? 9 : 8}
          error={error("commodityCode") ?? error("serviceCode") ?? error("commodityOrService")}
          fieldClassName="sm:col-span-3"
          name={name("classification")}
          required
        />
        <div className="flex items-start sm:col-span-1 sm:justify-end sm:pt-6">
          {onRemove && (
            <Button type="button" variant="ghost" aria-label={`Remover item ${index + 1}`} onClick={onRemove}>
              <X aria-hidden className="size-4" />
            </Button>
          )}
        </div>
        <Field label="Quantidade" error={error("quantity")} className="sm:col-span-2">
          <Input name={name("quantity")} required inputMode="decimal" defaultValue={service ? "1" : undefined} autoComplete="off" />
        </Field>
        <Field label="Unidade" error={error("unit")} className="sm:col-span-2">
          <Input name={name("unit")} required maxLength={6} defaultValue="UN" />
        </Field>
        <Field label="Valor do item" error={error("amount")} hint="Total, não o unitário" className="sm:col-span-3">
          <Input name={name("amount")} required inputMode="decimal" autoComplete="off" />
        </Field>
        <Field label="CST" error={error("taxSituation")} hint="Segue o cClassTrib" className="sm:col-span-2">
          <Input name={name("taxSituation")} required readOnly value={taxSituation} />
        </Field>
        <ClassificationField
          label="cClassTrib"
          name={name("taxClassification")}
          defaultValue="000001"
          onCode={(code) => setTaxSituation(code.slice(0, 3))}
          error={error("taxClassification")}
          hint="Vem impresso na nota"
          className="sm:col-span-5"
        />
        {service && (
          <>
            <Field label="ISS do item" error={error("iss")} hint="Em reais, já dentro do valor" className="sm:col-span-3">
              <Input name={name("iss")} inputMode="decimal" autoComplete="off" />
            </Field>
            <Field label="Código do serviço" error={error("serviceListCode")} hint="6 dígitos da lista nacional, se vier na nota" className="sm:col-span-4">
              <Input name={name("serviceListCode")} inputMode="numeric" autoComplete="off" />
            </Field>
          </>
        )}
        {activity && (
          <Field label="Atividade do Simples" error={error("activityCode")} className="sm:col-span-6">
            <Select name={name("activityCode")} defaultValue={service ? "07" : "01"} key={nature}>
              {[...SIMPLIFIED_ACTIVITIES, NOT_TAXED_ACTIVITY].map((option) => (
                <option key={option.code} value={option.code}>
                  {option.code}, {option.label}
                </option>
              ))}
            </Select>
          </Field>
        )}
      </div>
      <details className="mt-4">
        <summary className="w-fit cursor-pointer text-sm font-medium text-link">ICMS, PIS, COFINS e alíquotas do item</summary>
        <p className="mt-2 max-w-[75ch] text-sm text-muted">Destacados na nota, em reais. Eles já estão dentro do valor do item e saem da base da CBS e do IBS.</p>
        <div className="mt-3 grid gap-4 sm:grid-cols-3">
          <Field label="ICMS" error={error("icms")}>
            <Input name={name("icms")} inputMode="decimal" autoComplete="off" />
          </Field>
          <Field label="PIS" error={error("pis")}>
            <Input name={name("pis")} inputMode="decimal" autoComplete="off" />
          </Field>
          <Field label="COFINS" error={error("cofins")}>
            <Input name={name("cofins")} inputMode="decimal" autoComplete="off" />
          </Field>
        </div>
        <p className="mt-4 max-w-[75ch] text-sm text-muted">Alíquotas: preencha as três só se as da nota forem diferentes das vigentes.</p>
        <div className="mt-3 grid gap-4 sm:grid-cols-3">
          <Field label="CBS (%)" error={error("rates.cbs")}>
            <Input name={name("cbs")} inputMode="decimal" autoComplete="off" />
          </Field>
          <Field label="IBS estadual (%)" error={error("rates.ibsState")}>
            <Input name={name("ibsState")} inputMode="decimal" autoComplete="off" />
          </Field>
          <Field label="IBS municipal (%)" error={error("rates.ibsCity")}>
            <Input name={name("ibsCity")} inputMode="decimal" autoComplete="off" />
          </Field>
        </div>
      </details>
    </fieldset>
  );
}
