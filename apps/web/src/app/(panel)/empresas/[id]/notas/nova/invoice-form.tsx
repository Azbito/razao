"use client";

import { useState } from "react";
import { X } from "lucide-react";
import { issueInvoice, previewInvoice } from "./actions";
import { InvoicePreviewCard } from "./invoice-preview";
import { FailureAlert, submitKeepingValues, useAction } from "@/components/form";
import { CityField } from "@/components/city-field";
import { Alert, Badge, Button, Card, Field, Input, TextArea } from "@/components/ui";
import { Select } from "@/components/select";
import { ClassificationField, OfficialCodeField } from "@/components/official-codes";
import type { Schemas } from "@/lib/api/client";
import { GOODS_ACTIVITIES } from "@/lib/labels";
import { PAYMENT_METHODS, paymentMethodLabel } from "@/lib/payments";

type Profile = Schemas["InvoiceProfileView"];
type Errors = Record<string, string> | undefined;

type Props = {
  companyId: string;
  simplified: boolean;
  profiles: Profile[];
  appliedProfile: Profile;
  profileOrigin: string;
  production: boolean;
  nextNumber: number;
  series: number;
};

type Item = { key: number; code?: string; description?: string; commodityCode?: string; quantity?: string; unitPrice?: string };

const EXAMPLE = {
  recipient: {
    taxId: "11.444.777/0001-61",
    name: "Atacado Curitiba Ltda",
    street: "Av. Sete de Setembro",
    addressNumber: "200",
    district: "Centro",
    city: "Curitiba - PR",
    postalCode: "80010-000",
  },
  items: [
    { key: 0, code: "ARZ-01", description: "Arroz tipo 1 5kg", commodityCode: "10063021", quantity: "2", unitPrice: "600" },
    { key: 1, code: "FEI-01", description: "Feijão carioca 1kg", commodityCode: "07133319", quantity: "10", unitPrice: "8,50" },
  ],
};

export function InvoiceForm({ companyId, simplified, profiles, appliedProfile, profileOrigin, production, nextNumber, series }: Props) {
  const preview = useAction(previewInvoice.bind(null, companyId));
  const issue = useAction(issueInvoice.bind(null, companyId));
  const [items, setItems] = useState<Item[]>([{ key: 0 }]);
  const [recipient, setRecipient] = useState<Partial<typeof EXAMPLE.recipient>>({});
  const [formVersion, setFormVersion] = useState(0);
  const [lastAction, setLastAction] = useState<"preview" | "issue">("preview");
  const [previewIsOld, setPreviewIsOld] = useState(false);
  const [profileId, setProfileId] = useState("");
  const busy = preview.pending || issue.pending;
  const profile = profiles.find((candidate) => candidate.id === profileId) ?? appliedProfile;
  // Só o resultado do último botão: um erro antigo de emissão não fica por cima da prévia nova.
  const lastState = lastAction === "preview" ? preview.state : issue.state;
  const failure = !busy && lastState && !lastState.ok ? lastState : null;
  const errors: Errors = failure?.fields;
  const previewData = preview.state?.ok ? preview.state.data : undefined;

  function fillExample() {
    setRecipient(EXAMPLE.recipient);
    setItems(EXAMPLE.items);
    setPreviewIsOld(true);
    setFormVersion((version) => version + 1);
  }

  function changeItems(change: (current: Item[]) => Item[]) {
    setPreviewIsOld(true);
    setItems(change);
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
          Perfil <strong className="font-semibold text-ink">{appliedProfile.name}</strong> ({profileOrigin}) · série {series} · nota nº {nextNumber}
        </span>
        <Badge tone={production ? "danger" : "warning"}>{production ? "Produção: vale como nota" : "Homologação: sem valor fiscal"}</Badge>
        {!production && (
          <Button type="button" variant="ghost" className="ml-auto" onClick={fillExample}>
            Preencher exemplo
          </Button>
        )}
      </div>

      <Card title="Cliente">
        <div className="grid gap-4 sm:grid-cols-6">
          <Field label="CPF ou CNPJ" error={errors?.["recipient.taxId"]} className="sm:col-span-2">
            <Input name="taxId" required defaultValue={recipient.taxId} autoComplete="off" />
          </Field>
          <Field label="Nome ou razão social" error={errors?.["recipient.name"]} className="sm:col-span-4">
            <Input name="name" required maxLength={60} defaultValue={recipient.name} autoComplete="off" />
          </Field>
          <Field
            label="Inscrição estadual"
            error={errors?.["recipient.stateRegistration"]}
            hint="Vazio: não paga ICMS. ISENTO: paga e não tem inscrição"
            className="sm:col-span-2"
          >
            <Input name="stateRegistration" autoComplete="off" />
          </Field>
          <Field label="E-mail" error={errors?.["recipient.email"]} className="sm:col-span-4">
            <Input name="email" type="email" maxLength={60} autoComplete="off" />
          </Field>
          <Field label="Logradouro" error={errors?.["recipient.address.street"]} className="sm:col-span-3">
            <Input name="street" required maxLength={60} defaultValue={recipient.street} />
          </Field>
          <Field label="Número" error={errors?.["recipient.address.number"]}>
            <Input name="addressNumber" required maxLength={60} defaultValue={recipient.addressNumber} />
          </Field>
          <Field label="Complemento" error={errors?.["recipient.address.complement"]} className="sm:col-span-2">
            <Input name="complement" maxLength={60} />
          </Field>
          <Field label="Bairro" error={errors?.["recipient.address.district"]} className="sm:col-span-2">
            <Input name="district" required maxLength={60} defaultValue={recipient.district} />
          </Field>
          <CityField
            label="Município"
            name="city"
            required
            defaultValue={recipient.city}
            error={errors?.["recipient.address.cityCode"]}
            className="sm:col-span-2"
          />
          <Field label="CEP" error={errors?.["recipient.address.postalCode"]} className="sm:col-span-2">
            <Input name="postalCode" required inputMode="numeric" defaultValue={recipient.postalCode} />
          </Field>
        </div>
      </Card>

      <Card
        title="Itens"
        actions={
          <Button
            type="button"
            variant="secondary"
            onClick={() => changeItems((current) => [...current, { key: Math.max(...current.map((item) => item.key)) + 1 }])}
          >
            Adicionar item
          </Button>
        }
      >
        <div className="divide-y divide-line">
          {items.map((item, index) => (
            <ItemFields
              key={item.key}
              index={index}
              item={item}
              profile={profile}
              simplified={simplified}
              errors={errors}
              onRemove={items.length > 1 ? () => changeItems((current) => current.filter((other) => other.key !== item.key)) : undefined}
            />
          ))}
        </div>
      </Card>

      <Card title="Pagamento e observações">
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Perfil desta nota" error={errors?.profileId}>
            <Select name="profileId" value={profileId} onValueChange={(next) => setProfileId(next)}>
              <option value="">{appliedProfile.name}</option>
              {profiles
                .filter((candidate) => candidate.id !== appliedProfile.id)
                .map((candidate) => (
                  <option key={candidate.id} value={candidate.id}>
                    {candidate.name}
                  </option>
                ))}
            </Select>
          </Field>
          <Field label="Forma de pagamento" error={errors?.paymentMethod}>
            <Select name="paymentMethod" defaultValue="">
              <option value="">Do perfil ({paymentMethodLabel(profile.paymentMethod)})</option>
              {PAYMENT_METHODS.map((method) => (
                <option key={method.code} value={method.code}>
                  {method.label}
                </option>
              ))}
            </Select>
          </Field>
          <Field label="Informações complementares" error={errors?.additionalInformation} hint="Entram depois do texto do perfil" className="sm:col-span-2">
            <TextArea name="additionalInformation" maxLength={2000} placeholder="Pedido 123" />
          </Field>
        </div>
      </Card>

      {failure && <FailureAlert failure={failure} />}
      {previewData && previewIsOld && (
        <Alert tone="info" title="A nota mudou depois desta prévia.">
          Calcule de novo para ver os tributos atuais.
        </Alert>
      )}
      {previewData && <InvoicePreviewCard preview={previewData} />}

      <div className="flex flex-wrap gap-3">
        <Button type="submit" variant="secondary" data-action="preview" disabled={busy}>
          {preview.pending ? "Calculando…" : "Ver prévia dos tributos"}
        </Button>
        <Button type="submit" data-action="issue" disabled={busy}>
          {issue.pending ? "Enviando à SEFAZ…" : "Emitir NF-e"}
        </Button>
      </div>
    </form>
  );
}

type ItemProps = { index: number; item: Item; profile: Profile; simplified: boolean; errors: Errors; onRemove?: () => void };

function ItemFields({ index, item, profile, simplified, errors, onRemove }: ItemProps) {
  const name = (field: string) => `items.${index}.${field}`;
  const error = (field: string) => errors?.[`items[${index}].${field}`];
  return (
    <fieldset className="py-5 first:pt-0 last:pb-0">
      <legend className="sr-only">Item {index + 1}</legend>
      <div className="grid items-start gap-3 sm:grid-cols-[7rem_1fr_7rem_6rem_8rem_auto]">
        <Field label="Código" error={error("code")}>
          <Input name={name("code")} required maxLength={60} defaultValue={item.code} autoComplete="off" />
        </Field>
        <Field label="Descrição" error={error("description")}>
          <Input name={name("description")} required maxLength={120} defaultValue={item.description} autoComplete="off" />
        </Field>
        <OfficialCodeField label="NCM" length={8} error={error("commodityCode")} name={name("commodityCode")} required defaultValue={item.commodityCode} />
        <Field label="Qtd." error={error("quantity")}>
          <Input name={name("quantity")} required inputMode="decimal" defaultValue={item.quantity} autoComplete="off" />
        </Field>
        <Field label="Valor unitário" error={error("unitPrice")}>
          <Input name={name("unitPrice")} required inputMode="decimal" defaultValue={item.unitPrice} autoComplete="off" />
        </Field>
        <Button
          type="button"
          variant="ghost"
          aria-label={`Remover item ${index + 1}`}
          className="justify-self-start sm:mt-6"
          disabled={!onRemove}
          onClick={onRemove}
        >
          <X aria-hidden className="size-4" />
        </Button>
      </div>

      {/* O que o item muda em relação ao perfil. Campo inválido num <details> fechado trava o envio sem aviso: abre antes do foco. */}
      <details className="mt-3" onInvalidCapture={(event) => (event.currentTarget.open = true)}>
        <summary className="w-fit cursor-pointer text-sm font-medium text-link">Tributação, unidade e código de barras do item</summary>
        <div className="mt-3 grid gap-3 sm:grid-cols-4">
          <Field label="CST do IBS e da CBS" error={error("taxSituation")} hint={`Do perfil: ${profile.ibsCbs?.taxSituation ?? "000"}`}>
            <Input name={name("taxSituation")} inputMode="numeric" pattern="\d{3}" title="3 dígitos" autoComplete="off" />
          </Field>
          <ClassificationField
            label="cClassTrib"
            name={name("taxClassification")}
            emptyLabel={`Do perfil (${profile.ibsCbs?.taxClassification ?? "000001"})`}
            error={error("taxClassification")}
          />
          <Field label="CFOP" error={error("operationCode")} hint={`Do perfil: ${profile.inStateOperationCode} ou ${profile.interstateOperationCode}`}>
            <Input name={name("operationCode")} inputMode="numeric" pattern="\d{4}" title="4 dígitos" autoComplete="off" />
          </Field>
          <Field label="Unidade" error={error("unit")} hint={`Do perfil: ${profile.defaultUnit ?? "UN"}`}>
            <Input name={name("unit")} maxLength={6} autoComplete="off" />
          </Field>
          <Field label="Código de barras" error={error("gtin")} hint="GTIN, se o produto tiver">
            <Input name={name("gtin")} inputMode="numeric" autoComplete="off" />
          </Field>
          <Field label="CEST" error={error("substitutionCode")} hint="Produto da lista de substituição tributária">
            <Input name={name("substitutionCode")} inputMode="numeric" title="7 dígitos" autoComplete="off" />
          </Field>
          <Field label="ICMS do estado de destino (%)" error={error("destinationIcmsRate")} hint="Vazio: alíquota geral do estado">
            <Input name={name("destinationIcmsRate")} inputMode="decimal" autoComplete="off" />
          </Field>
          <Field label="Fundo de pobreza do destino (%)" error={error("destinationFundRate")} hint="Vazio: o padrão do estado">
            <Input name={name("destinationFundRate")} inputMode="decimal" autoComplete="off" />
          </Field>
          {simplified && (
            <Field label="Atividade do Simples" error={error("activityCode")} className="sm:col-span-2">
              <Select name={name("activityCode")} defaultValue="">
                <option value="">Do perfil{profile.activityCode ? ` (${profile.activityCode})` : ""}</option>
                {GOODS_ACTIVITIES.map((activity) => (
                  <option key={activity.code} value={activity.code}>
                    {activity.code}, {activity.label}
                  </option>
                ))}
              </Select>
            </Field>
          )}
        </div>
      </details>
    </fieldset>
  );
}
