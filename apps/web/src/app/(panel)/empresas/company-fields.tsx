"use client";

import { useState } from "react";
import { CityField } from "@/components/city-field";
import { Checkbox, Field, Input } from "@/components/ui";
import { Select } from "@/components/select";
import type { Schemas } from "@/lib/api/client";

type Props = { company?: Schemas["CompanyInfo"]; city?: string; errors?: Record<string, string> };

/** O que muda no cadastro. O CNPJ não muda: é ele que liga as notas à empresa. */
export function CompanyFields({ company, city, errors }: Props) {
  const [regime, setRegime] = useState<string>(company?.regime ?? "REGULAR");
  return (
    <>
      <Field label="Razão social" error={errors?.legalName} className="sm:col-span-4">
        <Input name="legalName" required maxLength={200} defaultValue={company?.legalName} autoComplete="off" />
      </Field>
      <CityField label="Município" name="city" required defaultValue={city} error={errors?.cityCode ?? errors?.state} className="sm:col-span-3" />
      <Field label="Regime" error={errors?.regime} hint="Matriz e filiais têm o mesmo" className="sm:col-span-3">
        <Select name="regime" value={regime} onValueChange={(next) => setRegime(next)}>
          <option value="REGULAR">Regular (Lucro Real ou Presumido)</option>
          <option value="SIMPLIFIED">Simples Nacional</option>
        </Select>
      </Field>
      {regime === "REGULAR" && (
        <fieldset className="grid gap-3 sm:col-span-6 sm:grid-cols-2">
          <legend className="mb-2 text-sm font-medium">Tributos antigos nas compras</legend>
          <Checkbox
            name="recoversIcms"
            defaultChecked={company?.recoversIcms ?? true}
            label="Recupera ICMS"
            hint="O ICMS da compra vira valor a recuperar. Desmarcado, entra no custo."
          />
          <Checkbox
            name="recoversPisCofins"
            defaultChecked={company?.recoversPisCofins ?? false}
            label="Recupera PIS e COFINS"
            hint="Só no Lucro Real, e só em notas até 28/02/2027."
          />
        </fieldset>
      )}
    </>
  );
}
