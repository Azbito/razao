import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, load, type Schemas } from "@/lib/api/client";
import { currentListView } from "@/lib/current-list-view";
import { percent } from "@/lib/format";
import { currentUser } from "@/lib/session";
import { RecordList, type Column } from "@/components/record-list";
import { Badge, EmptyState, LinkButton, Loading, PageTitle } from "@/components/ui";
import { ViewPicker } from "@/components/view-picker";
import { RemoveProfile } from "./remove-profile";

export const metadata: Metadata = { title: "Perfis de emissão" };

export default function InvoiceProfiles() {
  return (
    <div className="space-y-6">
      <PageTitle subtitle="As regras de imposto da nota: CFOP, ICMS, PIS, COFINS, CBS e IBS. Um perfil serve para várias empresas do mesmo regime.">Perfis de emissão</PageTitle>
      <Suspense fallback={<Loading />}>
        <ProfileList />
      </Suspense>
    </div>
  );
}

/** "18% / 12%", ou só o CST quando não há alíquota. */
function icmsSummary({ taxSituation, inStateRate, interstateRate, creditRate }: Schemas["InvoiceProfileDataIcms"]) {
  const kind = taxSituation.length === 3 ? "CSOSN" : "CST";
  if (creditRate !== undefined) return `${kind} ${taxSituation} · crédito de ${percent(creditRate)}`;
  if (inStateRate === undefined) return `${kind} ${taxSituation}`;
  return `${kind} ${taxSituation} · ${percent(inStateRate)} / ${interstateRate === undefined ? "4, 7 ou 12%" : percent(interstateRate)}`;
}

const contribution = ({ taxSituation, rate }: Schemas["InvoiceProfileDataContribution"]) => (rate === undefined ? `CST ${taxSituation}` : percent(rate));

const columns: Column<Schemas["InvoiceProfileView"]>[] = [
  {
    label: "Perfil",
    slot: "title",
    cell: ({ id, name, officeDefault, operationDescription }) => (
      <>
        <div className="flex flex-wrap items-center gap-2">
          <Link href={`/perfis/${id}`} className="font-medium hover:text-link">
            {name}
          </Link>
          {officeDefault && <Badge tone="positive">Padrão</Badge>}
        </div>
        <p className="text-xs text-muted">{operationDescription}</p>
      </>
    ),
  },
  { label: "CFOP", mono: true, cell: ({ inStateOperationCode, interstateOperationCode }) => `${inStateOperationCode} / ${interstateOperationCode}` },
  { label: "ICMS", className: "tabular text-xs whitespace-nowrap", cell: ({ icms }) => icmsSummary(icms) },
  { label: "PIS e COFINS", className: "tabular text-xs whitespace-nowrap", cell: ({ pis, cofins }) => `${contribution(pis)} / ${contribution(cofins)}` },
  { label: "IBS e CBS", mono: true, cell: ({ ibsCbs }) => `${ibsCbs?.taxSituation} / ${ibsCbs?.taxClassification}` },
];

const removeColumn: Column<Schemas["InvoiceProfileView"]> = { label: "Remover", slot: "actions", cell: ({ id, name }) => <RemoveProfile id={id} name={name} /> };

async function ProfileList() {
  const [user, view, client] = await Promise.all([currentUser(), currentListView(), api()]);
  const profiles = load(await client.GET("/api/invoice-profiles"));
  const create = user?.writes("INVOICING") && <LinkButton href="/perfis/novo">Novo perfil</LinkButton>;
  if (profiles.length === 0) {
    return <EmptyState action={create}>Nenhum perfil. Crie o primeiro e marque como padrão do escritório para começar a emitir.</EmptyState>;
  }
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-4">
        {create}
        <ViewPicker view={view} />
      </div>
      <RecordList view={view} items={profiles} itemKey={({ id }) => id} columns={user?.writes("INVOICING") ? [...columns, removeColumn] : columns} />
    </div>
  );
}
