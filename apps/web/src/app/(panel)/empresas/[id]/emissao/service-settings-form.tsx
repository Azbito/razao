"use client";

import { saveServiceSettings } from "./actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Card, Checkbox, Field, Input } from "@/components/ui";
import { Select } from "@/components/select";
import type { Schemas } from "@/lib/api/client";

type Props = { companyId: string; current: Schemas["ServiceSettingsData"] | null; simplified: boolean; readOnly: boolean };

export function ServiceSettingsForm({ companyId, current, simplified, readOnly }: Props) {
  const { state, action, errors } = useAction(saveServiceSettings.bind(null, companyId));
  return (
    <Form action={action} className="space-y-6">
      <fieldset disabled={readOnly}>
        <Card title="Numeração e ambiente da NFS-e">
          <div className="grid gap-4 sm:grid-cols-6">
            <Field label="Série" error={errors?.series}>
              <Input name="series" inputMode="numeric" pattern="\d{1,5}" title="1 a 49999" defaultValue={current?.series ?? 1} />
            </Field>
            <Field label="Próxima declaração" error={errors?.nextNumber} hint="Só para quem vem de outro emissor" className="sm:col-span-2">
              {/* Salvo, o número vira o placeholder: a key esvazia o campo para não reenviá-lo depois. */}
              <Input key={current?.nextNumber} name="nextNumber" inputMode="numeric" pattern="\d{1,15}" title="Só números" placeholder={String(current?.nextNumber ?? 1)} />
            </Field>
            <Field label="Ambiente da NFS-e" error={errors?.environment} className="sm:col-span-3">
              <Select name="environment" defaultValue={current?.environment ?? "TEST"}>
                <option value="TEST">Teste (sem valor fiscal)</option>
                <option value="PRODUCTION">Produção (vale como nota)</option>
              </Select>
            </Field>
            <Field
              label="Inscrição municipal"
              error={errors?.municipalRegistration}
              hint="Só se a prefeitura pôs a empresa no cadastro nacional. Fora disso, a nota é recusada com ela"
              className="sm:col-span-3"
            >
              <Input name="municipalRegistration" maxLength={20} defaultValue={current?.municipalRegistration} autoComplete="off" />
            </Field>
            <Checkbox
              name="sendsIssRate"
              defaultChecked={current?.sendsIssRate}
              label="Mandar a alíquota do ISS na nota"
              hint="Só se o município não a informou ao sistema nacional"
              className="self-center sm:col-span-3"
            />
            {simplified && (
              <Checkbox
                name="microEntrepreneur"
                defaultChecked={current?.microEntrepreneur}
                label="Microempreendedor individual (MEI)"
                hint="O ISS, a CBS e o IBS vão na guia mensal de valor fixo"
                className="sm:col-span-6"
              />
            )}
          </div>
        </Card>
      </fieldset>
      <ActionResult state={state} />
      {!readOnly && <SubmitButton pendingLabel="Salvando…">Salvar dados da NFS-e</SubmitButton>}
    </Form>
  );
}
