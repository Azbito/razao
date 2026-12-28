"use client";

import { useState } from "react";
import { saveMember } from "./actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Badge, Checkbox, Field } from "@/components/ui";
import { Select } from "@/components/select";
import type { Schemas } from "@/lib/api/client";

export type CompanyOption = { taxIdRoot: string; label: string };

export function MemberForm({ member, roles, companies }: { member: Schemas["TeamMember"]; roles: { id: string; name: string }[]; companies: CompanyOption[] }) {
  const { state, action } = useAction(saveMember.bind(null, member.id));
  const [all, setAll] = useState(member.allCompanies);
  const title = `member-${member.id}`;

  return (
    <section aria-labelledby={title} className="space-y-4 rounded-card border border-line bg-surface p-5">
      <div className="flex flex-wrap items-center gap-2">
        <h3 id={title} className="font-medium break-words">
          {member.name}
        </h3>
        {!member.roleId && !member.self && <Badge tone="warning">Sem função</Badge>}
        {member.self && <Badge tone="info">Você</Badge>}
        {member.email && <span className="text-xs text-muted">{member.email}</span>}
      </div>
      {member.self ? (
        <p className="text-sm text-muted">O próprio acesso só outro administrador muda.</p>
      ) : (
        <Form action={action} className="space-y-4">
          <Field label="Função" className="max-w-xs">
            <Select name="roleId" defaultValue={member.roleId ?? ""}>
              <option value="">Sem acesso</option>
              {roles.map(({ id, name }) => (
                <option key={id} value={id}>
                  {name}
                </option>
              ))}
            </Select>
          </Field>
          <fieldset className="space-y-2">
            <legend className="mb-2 text-sm font-medium">Empresas</legend>
            <Checkbox name="allCompanies" label="Todas, inclusive as cadastradas depois" checked={all} onChange={(event) => setAll(event.target.checked)} />
            {!all && (
              <div className="grid gap-2 sm:grid-cols-2">
                {companies.map(({ taxIdRoot, label }) => (
                  <Checkbox key={taxIdRoot} name="taxIdRoots" value={taxIdRoot} label={label} defaultChecked={member.taxIdRoots.includes(taxIdRoot)} />
                ))}
              </div>
            )}
          </fieldset>
          <ActionResult state={state} />
          <SubmitButton pendingLabel="Salvando…">Salvar acesso</SubmitButton>
        </Form>
      )}
    </section>
  );
}
