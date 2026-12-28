"use client";

import { useState } from "react";
import { issueServiceInvoice, previewServiceInvoice } from "./actions";
import { FailureAlert, submitKeepingValues, useAction } from "@/components/form";
import { CityField } from "@/components/city-field";
import { Alert, Badge, Button, Card, Checkbox, Fact, Facts, Field, Input, TextArea } from "@/components/ui";
import { Select } from "@/components/select";
import type { Schemas } from "@/lib/api/client";
import { formatDate, formatServiceCode, money, percent } from "@/lib/format";
import { DateField } from "@/components/date-field";

type Props = {
  companyId: string;
  services: Schemas["ServiceProfileView"][];
  production: boolean;
  number: number;
  series: number;
  microEntrepreneur: boolean;
  today: string;
};

const EXAMPLE = {
  amount: "2.500,00",
  taxId: "11.444.777/0001-61",
  name: "Atacado Curitiba Ltda",
  street: "Av. Sete de Setembro",
  addressNumber: "200",
  district: "Centro",
  city: "Curitiba - PR",
  postalCode: "80010-000",
};

export function ServiceInvoiceForm({ companyId, services, production, number, series, microEntrepreneur, today }: Props) {
  const preview = useAction(previewServiceInvoice.bind(null, companyId));
  const issue = useAction(issueServiceInvoice.bind(null, companyId));
  const [serviceId, setServiceId] = useState(services[0].id);
  const [example, setExample] = useState<Partial<typeof EXAMPLE>>({});
  const [formVersion, setFormVersion] = useState(0);
  const [lastAction, setLastAction] = useState<"preview" | "issue">("preview");
  const [previewIsOld, setPreviewIsOld] = useState(false);
  const busy = preview.pending || issue.pending;
  const service = services.find((candidate) => candidate.id === serviceId) ?? services[0];
  // Só o resultado do último botão: um erro antigo de emissão não fica por cima da prévia nova.
  const lastState = lastAction === "preview" ? preview.state : issue.state;
  const failure = !busy && lastState && !lastState.ok ? lastState : null;
  const errors = failure?.fields;
  const previewData = preview.state?.ok ? preview.state.data : undefined;

  function fillExample() {
    setExample(EXAMPLE);
    setPreviewIsOld(true);
    setFormVersion((version) => version + 1);
  }

  return (
    <form
      key={formVersion}
      onSubmit={submitKeepingValues((submitter) => {
        if (submitter?.dataset.action === "issue") {
          setLastAction("issue");
          return issue.action;
        }
        setLastAction("preview");
        setPreviewIsOld(false);
        return preview.action;
      })}
      onChange={() => setPreviewIsOld(true)}
      className="space-y-6"
    >
      <div className="flex flex-wrap items-center gap-2 text-sm text-muted">
        <span>
          Série {series} · declaração nº {number}
        </span>
        <Badge tone={production ? "danger" : "warning"}>{production ? "Produção: vale como nota" : "Teste: sem valor fiscal"}</Badge>
        {!production && (
          <Button type="button" variant="ghost" className="ml-auto" onClick={fillExample}>
            Preencher exemplo
          </Button>
        )}
      </div>

      <Card title="Serviço">
        <div className="grid gap-4 sm:grid-cols-6">
          <Field
            label="Serviço prestado"
            error={errors?.profileId}
            hint={`${formatServiceCode(service.serviceListCode)}, ISS de ${percent(service.issRate)}`}
            className="sm:col-span-4"
          >
            <Select name="profileId" value={service.id} onValueChange={(next) => setServiceId(next)}>
              {services.map((option) => (
                <option key={option.id} value={option.id}>
                  {option.name}
                </option>
              ))}
            </Select>
          </Field>
          <DateField
            label="Data do serviço"
            name="competence"
            error={errors?.competence}
            hint="Define o mês da apuração"
            required
            max={today}
            defaultValue={today}
            className="sm:col-span-2"
          />
          <Field label="Valor do serviço" error={errors?.amount} className="sm:col-span-2">
            <Input name="amount" required inputMode="decimal" defaultValue={example.amount} autoComplete="off" />
          </Field>
          <Field label="Desconto" error={errors?.discount} hint="Dado sem condição. Sai da base dos impostos" className="sm:col-span-2">
            <Input name="discount" inputMode="decimal" autoComplete="off" />
          </Field>
          <CityField label="Local da prestação" name="placeCity" error={errors?.placeCityCode} hint="Vazio: o município da empresa" className="sm:col-span-2" />
          <Field label="Descrição" error={errors?.description} className="sm:col-span-6">
            {/* A key traz o texto do serviço escolhido. */}
            <TextArea key={service.id} name="description" required maxLength={2000} defaultValue={service.description} />
          </Field>
        </div>
      </Card>

      <Card title="Cliente">
        <div className="grid gap-4 sm:grid-cols-6">
          <Field label="CPF ou CNPJ" error={errors?.["customer.taxId"]} className="sm:col-span-2">
            <Input name="taxId" required defaultValue={example.taxId} autoComplete="off" />
          </Field>
          <Field label="Nome ou razão social" error={errors?.["customer.name"]} className="sm:col-span-4">
            <Input name="name" required maxLength={150} defaultValue={example.name} autoComplete="off" />
          </Field>
          <Field label="E-mail" error={errors?.["customer.email"]} className="sm:col-span-3">
            <Input name="email" type="email" maxLength={80} autoComplete="off" />
          </Field>
          <Field label="Telefone" error={errors?.["customer.phone"]}>
            <Input name="phone" type="tel" autoComplete="off" />
          </Field>
          <Field label="Inscrição municipal" error={errors?.["customer.municipalRegistration"]} hint="Se o cliente informar" className="sm:col-span-2">
            <Input name="municipalRegistration" maxLength={20} autoComplete="off" />
          </Field>
          <Field label="Logradouro" error={errors?.["customer.address.street"]} className="sm:col-span-3">
            <Input name="street" required maxLength={255} defaultValue={example.street} autoComplete="off" />
          </Field>
          <Field label="Número" error={errors?.["customer.address.number"]}>
            <Input name="addressNumber" required maxLength={60} defaultValue={example.addressNumber} autoComplete="off" />
          </Field>
          <Field label="Complemento" error={errors?.["customer.address.complement"]} className="sm:col-span-2">
            <Input name="complement" maxLength={156} autoComplete="off" />
          </Field>
          <Field label="Bairro" error={errors?.["customer.address.district"]} className="sm:col-span-2">
            <Input name="district" required maxLength={60} defaultValue={example.district} autoComplete="off" />
          </Field>
          <CityField
            label="Município"
            name="customerCity"
            required
            defaultValue={example.city}
            error={errors?.["customer.address.cityCode"]}
            className="sm:col-span-2"
          />
          <Field label="CEP" error={errors?.["customer.address.postalCode"]} className="sm:col-span-2">
            <Input name="postalCode" required inputMode="numeric" defaultValue={example.postalCode} autoComplete="off" />
          </Field>
        </div>
      </Card>

      <Card title="Retenções e observações">
        <div className="grid gap-4 sm:grid-cols-6">
          <p className="max-w-[75ch] text-sm text-muted sm:col-span-6">O que o cliente desconta do pagamento e recolhe por conta própria. Em reais; vazio quando não há.</p>
          <Field label="PIS, COFINS e CSLL" error={errors?.contributions} className="sm:col-span-2">
            <Input name="contributions" inputMode="decimal" autoComplete="off" />
          </Field>
          <Field label="INSS" error={errors?.socialSecurity} className="sm:col-span-2">
            <Input name="socialSecurity" inputMode="decimal" autoComplete="off" />
          </Field>
          <Field label="Imposto de renda (IRRF)" error={errors?.incomeTax} className="sm:col-span-2">
            <Input name="incomeTax" inputMode="decimal" autoComplete="off" />
          </Field>
          {!microEntrepreneur && (
            <Checkbox
              name="issWithheld"
              label="O cliente retém o ISS"
              hint={`${percent(service.issRate)} do valor. Quem recolhe à prefeitura é ele`}
              className="sm:col-span-6"
            />
          )}
          <Field label="Informações complementares" error={errors?.additionalInformation} className="sm:col-span-6">
            <TextArea name="additionalInformation" maxLength={2000} placeholder="Contrato 45, parcela 3 de 12" />
          </Field>
        </div>
      </Card>

      {failure && <FailureAlert failure={failure} />}
      {previewData && previewIsOld && (
        <Alert tone="info" title="A nota mudou depois desta prévia.">
          Calcule de novo para ver os valores atuais.
        </Alert>
      )}
      {previewData && <PreviewCard preview={previewData} />}

      <div className="flex flex-wrap gap-3">
        <Button type="submit" variant="secondary" data-action="preview" disabled={busy}>
          {preview.pending ? "Calculando…" : "Ver prévia dos valores"}
        </Button>
        <Button type="submit" data-action="issue" disabled={busy}>
          {issue.pending ? "Enviando…" : "Emitir NFS-e"}
        </Button>
      </div>
    </form>
  );
}

function PreviewCard({ preview }: { preview: Schemas["ServiceInvoicePreview"] }) {
  return (
    <Card title={`Prévia: ${preview.profileName}, ${formatDate(preview.competence)}`}>
      <Facts>
        <Fact label="Serviço">{money(preview.amount)}</Fact>
        {preview.discount > 0 && <Fact label="Desconto">{money(preview.discount)}</Fact>}
        <Fact label="ISS">{money(preview.iss)}</Fact>
        <Fact label="Retido pelo cliente">{money(preview.withheld)}</Fact>
        <Fact label="CBS">{money(preview.cbs)}</Fact>
        <Fact label="IBS">{money(preview.ibs)}</Fact>
        <Fact label="O cliente paga">
          <strong className="font-semibold">{money(preview.netAmount)}</strong>
        </Fact>
      </Facts>
      <p className="mt-4 max-w-[75ch] text-sm text-muted">
        Previsão do Razão. Os valores que valem são os que o sistema nacional calcula ao autorizar.
        {!preview.reformCollected && " CBS e IBS são só informativos nesta data: a cobrança começa em 01/03/2027."}
      </p>
    </Card>
  );
}
