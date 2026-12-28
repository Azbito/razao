"use client";

import { useState } from "react";
import { saveProfile } from "./actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Card, Checkbox, Field, Input, TextArea } from "@/components/ui";
import { Select } from "@/components/select";
import { ClassificationField } from "@/components/official-codes";
import type { Schemas } from "@/lib/api/client";
import { decimalInput } from "@/lib/form-data";
import { GOODS_ACTIVITIES } from "@/lib/labels";
import { PAYMENT_METHODS } from "@/lib/payments";

type Profile = Schemas["InvoiceProfileView"];
type Errors = Record<string, string> | undefined;

const REGULAR_ICMS = [
  { code: "00", label: "tributada" },
  { code: "20", label: "com redução da base" },
  { code: "40", label: "isenta" },
  { code: "41", label: "não tributada" },
  { code: "50", label: "suspensão" },
  { code: "60", label: "já paga por substituição" },
];
const SIMPLIFIED_ICMS = [
  { code: "101", label: "tributada, com crédito ao cliente" },
  { code: "102", label: "tributada, sem crédito" },
  { code: "103", label: "isenta pela faixa de receita" },
  { code: "300", label: "imune" },
  { code: "400", label: "não tributada" },
  { code: "500", label: "já paga por substituição" },
  { code: "900", label: "outros" },
];
const REGULAR_CONTRIBUTIONS = [
  { code: "01", label: "alíquota básica" },
  { code: "02", label: "alíquota diferenciada" },
  { code: "04", label: "monofásica, revenda a zero" },
  { code: "05", label: "substituição tributária" },
  { code: "06", label: "alíquota zero" },
  { code: "07", label: "isenta" },
  { code: "08", label: "sem incidência" },
  { code: "09", label: "suspensão" },
];
const OTHER_CONTRIBUTIONS = [
  { code: "49", label: "outras saídas" },
  { code: "99", label: "outras operações" },
];
/** O contrato aceita código de origem de 0 a 8 (tabela A do ICMS). */
const ORIGINS = [
  "nacional",
  "estrangeira, importada por você",
  "estrangeira, comprada no Brasil",
  "nacional, com 40% a 70% importado",
  "nacional, por processo produtivo básico",
  "nacional, com até 40% importado",
  "estrangeira importada, sem similar nacional",
  "estrangeira comprada aqui, sem similar nacional",
  "nacional, com mais de 70% importado",
];

const isSimplified = (profile?: Profile) => profile !== undefined && profile.icms.taxSituation.length === 3;

export function ProfileForm({ id, current, readOnly }: { id: string | null; current?: Profile; readOnly: boolean }) {
  const { state, action, errors } = useAction(saveProfile.bind(null, id));
  const [simplified, setSimplified] = useState(isSimplified(current));
  const [taxSituation, setTaxSituation] = useState(current?.ibsCbs?.taxSituation ?? "000");

  return (
    <Form action={action} className="space-y-6">
      <fieldset disabled={readOnly} className="space-y-6">
        {/* A API só emite nota normal (finalidade 1). O campo mantém o valor ao salvar. */}
        <input type="hidden" name="purpose" value={current?.purpose ?? 1} />
        <Card title="Operação">
          <div className="grid gap-4 sm:grid-cols-6">
            <Field label="Nome do perfil" error={errors?.name} className="sm:col-span-4">
              <Input name="name" required maxLength={100} defaultValue={current?.name} placeholder="Venda de mercadoria, Lucro Presumido SP" />
            </Field>
            <Checkbox name="officeDefault" defaultChecked={current?.officeDefault} label="Padrão do escritório" hint="Vale para empresa sem perfil próprio" className="self-center sm:col-span-2" />
            <Field label="Regime das empresas" className="sm:col-span-2">
              <Select value={simplified ? "SIMPLIFIED" : "REGULAR"} onValueChange={(next) => setSimplified(next === "SIMPLIFIED")}>
                <option value="REGULAR">Regular</option>
                <option value="SIMPLIFIED">Simples Nacional</option>
              </Select>
            </Field>
            <Field label="Natureza da operação" error={errors?.operationDescription} className="sm:col-span-4">
              <Input name="operationDescription" required maxLength={60} defaultValue={current?.operationDescription ?? "Venda de mercadoria"} />
            </Field>
            <Field label="CFOP no estado" error={errors?.inStateOperationCode} hint="Começa com 5" className="sm:col-span-2">
              <Input name="inStateOperationCode" required pattern="5\d{3}" title="4 dígitos, começando com 5" defaultValue={current?.inStateOperationCode ?? "5102"} />
            </Field>
            <Field label="CFOP para outro estado" error={errors?.interstateOperationCode} hint="Começa com 6" className="sm:col-span-2">
              <Input name="interstateOperationCode" required pattern="6\d{3}" title="4 dígitos, começando com 6" defaultValue={current?.interstateOperationCode ?? "6102"} />
            </Field>
            <Field label="Unidade padrão" error={errors?.defaultUnit} className="sm:col-span-2">
              <Input name="defaultUnit" maxLength={6} defaultValue={current?.defaultUnit ?? "UN"} />
            </Field>
            <Field label="Presença do comprador" error={errors?.buyerPresence} className="sm:col-span-2">
              <Select name="buyerPresence" defaultValue={current?.buyerPresence ?? "9"}>
                <option value="1">Presencial</option>
                <option value="2">Internet</option>
                <option value="3">Teleatendimento</option>
                <option value="9">Outros, não presencial</option>
                <option value="0">Não se aplica</option>
              </Select>
            </Field>
            <Field label="Frete" error={errors?.freightMode} className="sm:col-span-2">
              <Select name="freightMode" defaultValue={current?.freightMode ?? "9"}>
                <option value="9">Sem frete</option>
                <option value="0">Por conta do emitente</option>
                <option value="1">Por conta do cliente</option>
                <option value="2">Por conta de terceiros</option>
              </Select>
            </Field>
            <Field label="Forma de pagamento" error={errors?.paymentMethod} className="sm:col-span-2">
              <Select name="paymentMethod" defaultValue={current?.paymentMethod ?? "15"}>
                {PAYMENT_METHODS.map((method) => (
                  <option key={method.code} value={method.code}>
                    {method.label}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label="Origem da mercadoria" error={errors?.goodsOrigin} hint="Importada muda o ICMS para outro estado" className="sm:col-span-4">
              <Select name="goodsOrigin" defaultValue={current?.goodsOrigin ?? 0}>
                {ORIGINS.map((label, code) => (
                  <option key={code} value={code}>
                    {code}, {label}
                  </option>
                ))}
              </Select>
            </Field>
            <Checkbox name="finalConsumer" defaultChecked={current?.finalConsumer} label="Venda para consumidor final" className="self-center sm:col-span-2" />
            {simplified && (
              <Field label="Atividade do Simples" error={errors?.activityCode} className="sm:col-span-4">
                <Select name="activityCode" defaultValue={current?.activityCode ?? "01"}>
                  {GOODS_ACTIVITIES.map((activity) => (
                    <option key={activity.code} value={activity.code}>
                      {activity.code}, {activity.label}
                    </option>
                  ))}
                </Select>
              </Field>
            )}
          </div>
        </Card>

        {/* A key troca os campos de uma vez: CST do regime regular não vale no Simples, nem o contrário. */}
        <Card key={String(simplified)} title="ICMS, PIS e COFINS">
          <div className="grid gap-4 sm:grid-cols-6">
            <IcmsFields current={isSimplified(current) === simplified ? current?.icms : undefined} simplified={simplified} errors={errors} />
            <ContributionFields prefix="pis" label="PIS" current={isSimplified(current) === simplified ? current?.pis : undefined} commonRate={0.65} simplified={simplified} errors={errors} />
            <ContributionFields prefix="cofins" label="COFINS" current={isSimplified(current) === simplified ? current?.cofins : undefined} commonRate={3} simplified={simplified} errors={errors} />
            <p className="text-xs text-muted sm:col-span-6">PIS e COFINS só entram em nota emitida até 28/02/2027. Depois disso a nota sai sem eles.</p>
          </div>
        </Card>

        <Card title="CBS e IBS">
          <div className="grid gap-4 sm:grid-cols-6">
            <Field label="CST" error={errors?.["ibsCbs.taxSituation"]} hint="Segue o cClassTrib" className="sm:col-span-1">
              <Input name="ibsCbsSituation" readOnly value={taxSituation} />
            </Field>
            <ClassificationField
              label="cClassTrib"
              name="taxClassification"
              defaultValue={current?.ibsCbs?.taxClassification ?? "000001"}
              onCode={(code) => setTaxSituation(code.slice(0, 3))}
              error={errors?.["ibsCbs.taxClassification"]}
              hint="Classificação tributária da Receita"
              className="sm:col-span-3"
            />
            <p className="self-end pb-2 text-xs text-muted sm:col-span-2">
              {simplified ? "As alíquotas vêm das efetivas do mês, informadas em cada empresa." : "As alíquotas vêm da calculadora da Receita, na hora da emissão."}
            </p>
            <Field label="Informações complementares" error={errors?.additionalInformation} hint="Sai em toda nota deste perfil" className="sm:col-span-6">
              <TextArea name="additionalInformation" maxLength={2000} defaultValue={current?.additionalInformation} />
            </Field>
          </div>
        </Card>
      </fieldset>

      <ActionResult state={state} />
      {!readOnly && <SubmitButton pendingLabel="Salvando…">{id ? "Salvar perfil" : "Criar perfil"}</SubmitButton>}
    </Form>
  );
}

function IcmsFields({ current, simplified, errors }: { current?: Profile["icms"]; simplified: boolean; errors: Errors }) {
  const [situation, setSituation] = useState(current?.taxSituation ?? (simplified ? "102" : "00"));
  const taxed = situation === "00" || situation === "20";
  return (
    <>
      <Field label={simplified ? "CSOSN do ICMS" : "CST do ICMS"} error={errors?.["icms.taxSituation"]} className="sm:col-span-6">
        <Select name="icmsSituation" value={situation} onValueChange={(next) => setSituation(next)}>
          {(simplified ? SIMPLIFIED_ICMS : REGULAR_ICMS).map((option) => (
            <option key={option.code} value={option.code}>
              {option.code}, {option.label}
            </option>
          ))}
        </Select>
      </Field>
      {taxed && (
        <>
          <Field label="ICMS no estado (%)" error={errors?.["icms.ratesInformed"] ?? errors?.["icms.inStateRate"]} className="sm:col-span-2">
            <Input name="icmsInStateRate" required inputMode="decimal" defaultValue={decimalInput(current?.inStateRate ?? 18)} />
          </Field>
          <Field label="ICMS para outro estado (%)" error={errors?.["icms.interstateRate"]} hint="Vazio: 4%, 7% ou 12%, conforme o destino" className="sm:col-span-2">
            <Input name="icmsInterstateRate" inputMode="decimal" defaultValue={decimalInput(current?.interstateRate)} />
          </Field>
        </>
      )}
      {situation === "20" && (
        <Field label="Redução da base (%)" error={errors?.["icms.baseReductionInformed"] ?? errors?.["icms.baseReduction"]} className="sm:col-span-2">
          <Input name="icmsBaseReduction" required inputMode="decimal" defaultValue={decimalInput(current?.baseReduction)} />
        </Field>
      )}
      {situation === "101" && (
        <Field label="Crédito ao cliente (%)" error={errors?.["icms.creditRateInformed"] ?? errors?.["icms.creditRate"]} hint="Alíquota de ICMS da sua faixa" className="sm:col-span-2">
          <Input name="icmsCreditRate" required inputMode="decimal" defaultValue={decimalInput(current?.creditRate)} />
        </Field>
      )}
      {!simplified && situation !== "00" && (
        <Field label="Código do benefício (cBenef)" error={errors?.["icms.benefitCode"]} hint="Alguns estados exigem" className="sm:col-span-2">
          <Input name="icmsBenefitCode" maxLength={10} defaultValue={current?.benefitCode} autoComplete="off" />
        </Field>
      )}
    </>
  );
}

type ContributionProps = { prefix: "pis" | "cofins"; label: string; current?: Profile["pis"]; commonRate: number; simplified: boolean; errors: Errors };

function ContributionFields({ prefix, label, current, commonRate, simplified, errors }: ContributionProps) {
  const [situation, setSituation] = useState(current?.taxSituation ?? (simplified ? "49" : "01"));
  const taxed = situation === "01" || situation === "02";
  const options = simplified ? OTHER_CONTRIBUTIONS : [...REGULAR_CONTRIBUTIONS, ...OTHER_CONTRIBUTIONS];
  return (
    <>
      <Field label={`CST do ${label}`} error={errors?.[`${prefix}.taxSituation`]} className="sm:col-span-2">
        <Select name={`${prefix}Situation`} value={situation} onValueChange={(next) => setSituation(next)}>
          {options.map((option) => (
            <option key={option.code} value={option.code}>
              {option.code}, {option.label}
            </option>
          ))}
        </Select>
      </Field>
      <Field label={`${label} (%)`} error={errors?.[`${prefix}.rateInformed`] ?? errors?.[`${prefix}.rate`]}>
        <Input
          name={`${prefix}Rate`}
          inputMode="decimal"
          disabled={!taxed}
          required={taxed}
          key={String(taxed)}
          defaultValue={taxed ? decimalInput(current?.rate ?? commonRate) : ""}
        />
      </Field>
    </>
  );
}
