import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, load, type Schemas } from "@/lib/api/client";
import { currentListView } from "@/lib/current-list-view";
import { formatDate, formatTaxId, money, monthLabel } from "@/lib/format";
import { SERVICE_INVOICE_STATUS } from "@/lib/labels";
import { monthFromQuery, pageFromQuery, queryText } from "@/lib/period";
import { currentUser } from "@/lib/session";
import { FilterSelect, ListFilters } from "@/components/list-filters";
import { Pagination } from "@/components/pagination";
import { RecordList, type Column } from "@/components/record-list";
import { Badge, DownloadLink, EmptyState, LinkButton, Loading } from "@/components/ui";
import { ViewPicker } from "@/components/view-picker";
import { KindLinks } from "../kind-links";

export const metadata: Metadata = { title: "Notas de serviço" };

type ServiceInvoice = Schemas["ServiceInvoiceView"];
const STATUSES = ["AUTHORIZED", "PENDING", "REJECTED", "CANCELLING", "CANCELLED"] as const satisfies readonly ServiceInvoice["status"][];

const columns = (companyId: string): Column<ServiceInvoice>[] => [
  {
    label: "Nota",
    slot: "title",
    className: "whitespace-nowrap",
    cell: ({ id, number, declarationNumber }) => (
      <Link href={`/empresas/${companyId}/notas/servicos/${id}`} className="tabular font-medium text-link underline-offset-4 hover:underline">
        {/* O número é do sistema nacional: antes da resposta só existe o da declaração. */}
        {number ? `NFS-e ${number}` : `Declaração ${declarationNumber}`}
      </Link>
    ),
  },
  {
    label: "Cliente",
    slot: "lead",
    cell: ({ customer }) => (
      <>
        <p>{customer.name}</p>
        <p className="font-mono text-xs text-muted">{formatTaxId(customer.taxId)}</p>
      </>
    ),
  },
  { label: "Data do serviço", className: "tabular whitespace-nowrap", cell: ({ competence }) => formatDate(competence) },
  { label: "Serviço", numeric: true, cell: ({ amount }) => money(amount) },
  { label: "ISS", numeric: true, cell: ({ iss }) => money(iss) },
  { label: "O cliente paga", numeric: true, cell: ({ netAmount }) => money(netAmount) },
  {
    label: "Situação",
    slot: "status",
    cell: ({ status, environment }) => (
      <>
        <Badge tone={SERVICE_INVOICE_STATUS[status].tone}>{SERVICE_INVOICE_STATUS[status].label}</Badge>
        {environment === "TEST" && <Badge tone="warning">Teste</Badge>}
      </>
    ),
  },
  {
    label: "Arquivos",
    slot: "actions",
    cell: ({ id, number }) =>
      number && (
        <span className="flex justify-end gap-3">
          <DownloadLink href={`/nfse/${id}/danfse`} target="_blank" className="text-xs" aria-label={`PDF da nota ${number}`}>
            PDF
          </DownloadLink>
          <DownloadLink href={`/nfse/${id}/xml`} className="text-xs" aria-label={`XML da nota ${number}`}>
            XML
          </DownloadLink>
        </span>
      ),
  },
];

export default function ServiceInvoices(props: PageProps<"/empresas/[id]/notas/servicos">) {
  return (
    <Suspense fallback={<Loading />}>
      <List {...props} />
    </Suspense>
  );
}

async function List({ params, searchParams }: PageProps<"/empresas/[id]/notas/servicos">) {
  const [{ id }, query, user, view, client] = await Promise.all([params, searchParams, currentUser(), currentListView(), api()]);
  const period = monthFromQuery(query);
  const search = queryText(query, "search");
  const status = STATUSES.find((option) => option === query.status);
  const result = load(
    await client.GET("/api/companies/{companyId}/service-invoices", {
      params: { path: { companyId: id }, query: { period, status, search: search || undefined, page: pageFromQuery(query) } },
    }),
  );
  const filtered = search !== "" || status !== undefined;

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-4">
        <KindLinks companyId={id} current="notas/servicos" period={period} />
        {result.items.length > 0 && <ViewPicker view={view} />}
      </div>
      <div className="flex flex-wrap items-end justify-between gap-4">
        <ListFilters period={period} search={search} searchHint="Número, cliente ou chave">
          <FilterSelect
            label="Situação"
            name="status"
            value={status ?? ""}
            all="Todas"
            options={STATUSES.map((value) => ({ value, label: SERVICE_INVOICE_STATUS[value].label }))}
          />
        </ListFilters>
        {user?.writes("INVOICING") && <LinkButton href={`/empresas/${id}/notas/servicos/nova`}>Emitir NFS-e</LinkButton>}
      </div>
      {result.items.length === 0 ? (
        <EmptyState>
          {filtered ? `Nenhuma nota de ${monthLabel(period)} com esse filtro. Limpe a busca ou troque a situação.` : `Nenhum serviço de ${monthLabel(period)} com NFS-e.`}
        </EmptyState>
      ) : (
        <>
          <RecordList view={view} items={result.items} itemKey={(invoice) => invoice.id} columns={columns(id)} />
          <Pagination {...result} query={query} />
        </>
      )}
    </div>
  );
}
