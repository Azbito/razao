"use client";

import { useState, useTransition } from "react";
import { removeRole, saveRole } from "./actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Button, Checkbox, Field, Input } from "@/components/ui";
import { Select } from "@/components/select";
import type { ActionState } from "@/lib/action";
import type { Schemas } from "@/lib/api/client";
import { AREAS } from "@/lib/permissions";

export function RoleForm({ role }: { role?: Schemas["TeamRole"] }) {
  const { state, action, errors } = useAction(saveRole.bind(null, role?.id ?? null));
  const [administrator, setAdministrator] = useState(role?.administrator ?? false);
  const [removal, setRemoval] = useState<ActionState>(null);
  const [removing, startRemoval] = useTransition();

  const remove = (id: string, name: string) => {
    if (confirm(`Apagar a função ${name}? Não dá para desfazer.`)) startRemoval(async () => setRemoval(await removeRole(id)));
  };

  return (
    <Form action={action} className="space-y-4">
      <Field label="Nome da função" error={errors?.name} className="max-w-xs">
        <Input name="name" required maxLength={60} defaultValue={role?.name} />
      </Field>
      <Checkbox
        name="administrator"
        label="Administra o escritório"
        hint="Acesso a tudo, em todas as empresas, e libera os outros."
        checked={administrator}
        onChange={(event) => setAdministrator(event.target.checked)}
      />
      {!administrator && (
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {AREAS.map(({ area, label, hint }) => (
            <Field key={area} label={label} hint={hint}>
              <Select name={area} defaultValue={role?.permissions[area] ?? "NONE"}>
                <option value="NONE">Sem acesso</option>
                <option value="READ">Consulta</option>
                <option value="WRITE">Consulta e altera</option>
              </Select>
            </Field>
          ))}
        </div>
      )}
      <ActionResult state={state} />
      <ActionResult state={removal} />
      <div className="flex flex-wrap gap-2">
        <SubmitButton pendingLabel="Salvando…">{role ? "Salvar função" : "Criar função"}</SubmitButton>
        {role && role.members === 0 && (
          <Button type="button" variant="danger" disabled={removing} onClick={() => remove(role.id, role.name)}>
            Apagar
          </Button>
        )}
      </div>
    </Form>
  );
}
