import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, load, type Schemas } from "@/lib/api/client";
import { currentListView } from "@/lib/current-list-view";
import { formatServiceCode, percent } from "@/lib/format";
import { currentUser } from "@/lib/session";
import { RecordList, type Column } from "@/components/record-list";
import { EmptyState, LinkButton, Loading, PageTitle } from "@/components/ui";
import { ViewPicker } from "@/components/view-picker";
import { RemoveService } from "./remove-service";

export const metadata: Metadata = { title: "Serviços" };

export default function Services() {
  return (
    <div className="space-y-6">
      <PageTitle subtitle="O que as empresas do escritório prestam. Cada serviço guarda os códigos, a alíquota de ISS e o texto que vão na NFS-e.">Serviços</PageTitle>
      <Suspense fallback={<Loading />}>
        <ServiceList />
      </Suspense>
    </div>
  );
}

const columns: Column<Schemas["ServiceProfileView"]>[] = [
  {
    label: "Serviço",
    slot: "title",
    cell: ({ id, name }) => (
      <Link href={`/servicos/${id}`} className="font-medium hover:text-link">
        {name}
      </Link>
    ),
  },
  {
    label: "Lista nacional",
    slot: "lead",
    className: "max-w-[45ch]",
    cell: ({ serviceListCode, serviceListName }) => (
      <>
        <span className="font-mono text-xs">{formatServiceCode(serviceListCode)}</span>
        <span className="block text-xs text-muted">{serviceListName}</span>
      </>
    ),
  },
  { label: "NBS", mono: true, cell: ({ serviceCode }) => serviceCode },
  { label: "ISS", numeric: true, cell: ({ issRate }) => percent(issRate) },
];

const removeColumn: Column<Schemas["ServiceProfileView"]> = { label: "Remover", slot: "actions", cell: ({ id, name }) => <RemoveService id={id} name={name} /> };

async function ServiceList() {
  const [user, view, client] = await Promise.all([currentUser(), currentListView(), api()]);
  const services = load(await client.GET("/api/service-profiles"));
  const create = user?.writes("INVOICING") && <LinkButton href="/servicos/novo">Novo serviço</LinkButton>;
  if (services.length === 0) {
    return <EmptyState action={create}>Nenhum serviço cadastrado. A NFS-e sai a partir de um deles.</EmptyState>;
  }
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-4">
        {create}
        <ViewPicker view={view} />
      </div>
      <RecordList view={view} items={services} itemKey={({ id }) => id} columns={user?.writes("INVOICING") ? [...columns, removeColumn] : columns} />
    </div>
  );
}
