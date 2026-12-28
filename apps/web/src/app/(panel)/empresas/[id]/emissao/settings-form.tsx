"use client";

import { saveSettings } from "./actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Card, Checkbox, Field, Input } from "@/components/ui";
import { Select } from "@/components/select";
import type { Schemas } from "@/lib/api/client";

type Props = {
  companyId: string;
  current: Schemas["InvoiceSettingsData"] | null;
  profiles: { id: string; name: string; officeDefault: boolean }[];
  simplified: boolean;
  readOnly: boolean;
};

export function SettingsForm({ companyId, current, profiles, simplified, readOnly }: Props) {
  const { state, action, errors } = useAction(saveSettings.bind(null, companyId));
  const officeDefault = profiles.find((profile) => profile.officeDefault);
  const address = current?.address;

  return (
    <Form action={action} className="space-y-6">
      <fieldset disabled={readOnly} className="space-y-6">
        <Card title="Emitente">
          <div className="grid gap-4 sm:grid-cols-6">
            <Field label="Inscrição estadual" error={errors?.stateRegistration} hint="Só números, ou ISENTO" className="sm:col-span-2">
              <Input name="stateRegistration" required defaultValue={current?.stateRegistration} autoComplete="off" />
            </Field>
            <Field label="Logradouro" error={errors?.["address.street"]} className="sm:col-span-3">
              <Input name="street" required maxLength={60} defaultValue={address?.street} />
            </Field>
            <Field label="Número" error={errors?.["address.number"]}>
              <Input name="number" required maxLength={60} defaultValue={address?.number} />
            </Field>
            <Field label="Complemento" error={errors?.["address.complement"]} className="sm:col-span-2">
              <Input name="complement" maxLength={60} defaultValue={address?.complement} />
            </Field>
            <Field label="Bairro" error={errors?.["address.district"]} className="sm:col-span-2">
              <Input name="district" required maxLength={60} defaultValue={address?.district} />
            </Field>
            <Field label="Município" error={errors?.["address.city"]} hint="UF e código IBGE vêm do cadastro" className="sm:col-span-2">
              <Input name="city" required maxLength={60} defaultValue={address?.city} />
            </Field>
            <Field label="CEP" error={errors?.["address.postalCode"]} className="sm:col-span-2">
              <Input name="postalCode" required inputMode="numeric" defaultValue={address?.postalCode} />
            </Field>
            {simplified && (
              <Checkbox
                name="microEntrepreneur"
                defaultChecked={current?.microEntrepreneur}
                label="Microempreendedor individual (MEI)"
                hint="A nota sai sem CBS e IBS destacados"
                className="self-center sm:col-span-4"
              />
            )}
          </div>
        </Card>

        <Card title="Numeração, ambiente e perfil">
          <div className="grid gap-4 sm:grid-cols-6">
            <Field label="Série" error={errors?.series}>
              <Input name="series" inputMode="numeric" pattern="\d{1,3}" title="0 a 999" defaultValue={current?.series ?? 1} />
            </Field>
            <Field label="Próximo número" error={errors?.nextNumber} hint="Só para quem vem de outro emissor" className="sm:col-span-2">
              {/* Salvo, o número vira o placeholder: a key esvazia o campo para não reenviá-lo depois. */}
              <Input key={current?.nextNumber} name="nextNumber" inputMode="numeric" pattern="\d{1,9}" title="Só números" placeholder={String(current?.nextNumber ?? 1)} />
            </Field>
            <Field label="Ambiente da SEFAZ" error={errors?.environment} className="sm:col-span-3">
              <Select name="environment" defaultValue={current?.environment ?? "TEST"}>
                <option value="TEST">Homologação (sem valor fiscal)</option>
                <option value="PRODUCTION">Produção (vale como nota)</option>
              </Select>
            </Field>
            <Field label="Perfil de emissão da empresa" error={errors?.defaultProfileId} className="sm:col-span-6">
              <Select name="defaultProfileId" defaultValue={current?.defaultProfileId ?? ""}>
                <option value="">{officeDefault ? `Padrão do escritório (${officeDefault.name})` : "Padrão do escritório (nenhum definido)"}</option>
                {profiles.map((profile) => (
                  <option key={profile.id} value={profile.id}>
                    {profile.name}
                  </option>
                ))}
              </Select>
            </Field>
          </div>
        </Card>
      </fieldset>

      <ActionResult state={state} />
      {!readOnly && <SubmitButton pendingLabel="Salvando…">Salvar dados de emissão</SubmitButton>}
    </Form>
  );
}
