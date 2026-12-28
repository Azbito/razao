import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, load, type Schemas } from "@/lib/api/client";
import { currentListView } from "@/lib/current-list-view";
import { formatTaxId } from "@/lib/format";
import { REGIME } from "@/lib/labels";
import { queryText } from "@/lib/period";
import { currentUser } from "@/lib/session";
import { RecordList, type Column } from "@/components/record-list";
import { Badge, Button, EmptyState, Field, Input, Loading, PageTitle } from "@/components/ui";
import { ViewPicker } from "@/components/view-picker";
import { NewCompany } from "./new-company";

export const metadata: Metadata = { title: "Empresas" };

/** Com poucas empresas a busca só ocuparia espaço. */
const SEARCH_FROM = 10;

export default function Companies(props: PageProps<"/empresas">) {
  return (
    <div className="space-y-6">
      <PageTitle subtitle="Clientes do escritório. Outro escritório não vê as suas.">Empresas</PageTitle>
      <Suspense fallback={<Loading />}>
        <CompanyList {...props} />
      </Suspense>
    </div>
  );
}

const columns: Column<Schemas["CompanyInfo"]>[] = [
  {
    label: "Razão social",
    slot: "title",
    cell: ({ id, legalName }) => (
      <Link href={`/empresas/${id}/notas`} className="font-medium text-ink hover:text-link">
        {legalName}
      </Link>
    ),
  },
  { label: "CNPJ", mono: true, cell: ({ taxId }) => formatTaxId(taxId) },
  { label: "UF", cell: ({ state }) => state },
  { label: "Regime", slot: "status", cell: ({ regime }) => <Badge tone={REGIME[regime].tone}>{REGIME[regime].label}</Badge> },
];

const plain = (text: string) => text.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase();

async function CompanyList({ searchParams }: PageProps<"/empresas">) {
  const [query, user, view, client] = await Promise.all([searchParams, currentUser(), currentListView(), api()]);
  const all = load(await client.GET("/api/companies"));
  const search = queryText(query, "search");
  const code = search.replace(/[^0-9A-Za-z]/g, "").toUpperCase();
  const companies = search ? all.filter((company) => plain(company.legalName).includes(plain(search)) || (code !== "" && company.taxId.includes(code))) : all;

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-4">
        {/* O formulário aberto ocupa a linha toda; o botão, só o tamanho dele. */}
        {user?.writes("COMPANIES") && user.allCompanies && (
          <div className="has-[form]:w-full">
            <NewCompany />
          </div>
        )}
        {companies.length > 0 && <ViewPicker view={view} />}
      </div>
      {all.length >= SEARCH_FROM && (
        <form key={search} className="flex flex-wrap items-end gap-2">
          <Field label="Buscar empresa" className="w-full sm:w-80">
            <Input type="search" name="search" defaultValue={search} placeholder="Razão social ou CNPJ" autoComplete="off" />
          </Field>
          <Button type="submit" variant="secondary">
            Buscar
          </Button>
        </form>
      )}
      {all.length === 0 ? (
        <EmptyState>{user?.writes("COMPANIES") && user.allCompanies ? "Cadastre a primeira empresa para emitir notas e registrar compras." : "O escritório ainda não cadastrou empresas."}</EmptyState>
      ) : companies.length === 0 ? (
        <EmptyState>Nenhuma empresa com “{search}”. Confira o nome ou o CNPJ.</EmptyState>
      ) : (
        <RecordList view={view} items={companies} itemKey={({ id }) => id} columns={columns} />
      )}
    </div>
  );
}
