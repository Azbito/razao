import type { Metadata } from "next";
import { redirect } from "next/navigation";
import { Suspense } from "react";
import { MemberForm, type CompanyOption } from "./member-form";
import { RoleForm } from "./role-form";
import { Loading, PageTitle, SectionTitle } from "@/components/ui";
import { api, load, type Schemas } from "@/lib/api/client";
import { formatTaxId } from "@/lib/format";
import { currentUser } from "@/lib/session";

export const metadata: Metadata = { title: "Equipe" };

export default function Team() {
  return (
    <div className="space-y-6">
      <PageTitle subtitle="O que cada pessoa vê e altera. Quem é novo aparece aqui depois de entrar uma vez.">Equipe</PageTitle>
      <Suspense fallback={<Loading rows={6} />}>
        <Content />
      </Suspense>
    </div>
  );
}

/** Matriz e filiais têm a mesma raiz de CNPJ e são liberadas juntas. A matriz (0001) dá o nome. */
function byTaxIdRoot(companies: Schemas["CompanyInfo"][]): CompanyOption[] {
  const groups = Map.groupBy(companies, (company) => company.taxId.slice(0, 8));
  return [...groups].map(([taxIdRoot, establishments]) => {
    const [head] = establishments.toSorted((a, b) => a.taxId.localeCompare(b.taxId));
    const others = establishments.length - 1;
    const branches = others === 0 ? "" : ` e ${others} ${others === 1 ? "filial" : "filiais"}`;
    return { taxIdRoot, label: `${head.legalName} (${formatTaxId(head.taxId)})${branches}` };
  });
}

async function Content() {
  const user = await currentUser();
  if (!user?.administrator) redirect("/sem-acesso");
  const client = await api();
  const [members, roles, companies] = await Promise.all([
    client.GET("/api/team/members").then(load),
    client.GET("/api/team/roles").then(load),
    client.GET("/api/companies").then(load),
  ]);
  const options = byTaxIdRoot(companies);
  const roleOptions = roles.map(({ id, name }) => ({ id, name }));

  return (
    <div className="space-y-12">
      <section className="space-y-4">
        <SectionTitle>Pessoas</SectionTitle>
        {members.map((member) => (
          <MemberForm key={member.id} member={member} roles={roleOptions} companies={options} />
        ))}
      </section>
      <section className="space-y-4">
        <SectionTitle subtitle="Mudar uma função muda o acesso de todo mundo que está nela.">Funções</SectionTitle>
        {roles.map((role) => (
          <details key={role.id} className="rounded-card border border-line bg-surface">
            <summary className="cursor-pointer px-5 py-3 text-sm font-semibold">
              {role.name} <span className="font-normal text-muted">· {role.members === 1 ? "1 pessoa" : `${role.members} pessoas`}</span>
            </summary>
            <div className="border-t border-line p-5">
              <RoleForm role={role} />
            </div>
          </details>
        ))}
        <details className="rounded-card border border-dashed border-line-strong">
          <summary className="cursor-pointer px-5 py-3 text-sm font-semibold">Nova função</summary>
          <div className="border-t border-line p-5">
            <RoleForm />
          </div>
        </details>
      </section>
    </div>
  );
}
