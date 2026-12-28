import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, load, type Schemas } from "@/lib/api/client";
import { currentListView } from "@/lib/current-list-view";
import { formatDateTime, formatTaxId, money, monthLabel } from "@/lib/format";
import { INVOICE_STATUS } from "@/lib/labels";
import { monthFromQuery, pageFromQuery, queryText } from "@/lib/period";
import { currentUser } from "@/lib/session";
import { FilterSelect, ListFilters } from "@/components/list-filters";
import { Pagination } from "@/components/pagination";
import { RecordList, type Column } from "@/components/record-list";
import { Badge, DownloadLink, EmptyState, LinkButton, Loading } from "@/components/ui";
import { ViewPicker } from "@/components/view-picker";
import { KindLinks } from "./kind-links";

export const metadata: Metadata = { title: "Notas fiscais" };

type Invoice = Schemas["InvoiceView"];
const STATUSES = ["AUTHORIZED", "PENDING", "REJECTED", "CANCELLING", "CANCELLED"] as const satisfies readonly Invoice["status"][];

const columns = (companyId: string): Column<Invoice>[] => [
  {
    label: "Nota",
    slot: "title",
    className: "whitespace-nowrap",
    cell: ({ id, number, series }) => (
      <Link href={`/empresas/${companyId}/notas/${id}`} className="tabular font-medium text-link underline-offset-4 hover:underline">
        NF-e {number}<span className="font-normal text-muted">, série {series}</span>
      </Link>
    ),
  },
  {
    label: "Cliente",
    slot: "lead",
    cell: ({ recipient }) => (
      <>
        <p>{recipient.name}</p>
        <p className="font-mono text-xs text-muted">{formatTaxId(recipient.taxId)}</p>
      </>
    ),
  },
  { label: "Emitida em", className: "tabular whitespace-nowrap", cell: ({ issuedAt }) => formatDateTime(issuedAt) },
  { label: "Valor", numeric: true, cell: ({ totalAmount }) => money(totalAmount) },
  { label: "CBS", numeric: true, cell: ({ cbs }) => money(cbs) },
  { label: "IBS", numeric: true, cell: ({ ibs }) => money(ibs) },
  {
    label: "Situação",
    slot: "status",
    cell: ({ status, environment }) => (
      <>
        <Badge tone={INVOICE_STATUS[status].tone}>{INVOICE_STATUS[status].label}</Badge>
        {environment === "TEST" && <Badge tone="warning">Homologação</Badge>}
      </>
    ),
  },
  {
    label: "Arquivos",
    slot: "actions",
    // Rejeitada ou esperando resposta, a nota ainda não existe para o cliente: não há o que baixar.
    cell: ({ id, number, status }) =>
      status !== "PENDING" &&
      status !== "REJECTED" && (
        <span className="flex justify-end gap-3">
          <DownloadLink href={`/notas/${id}/danfe`} target="_blank" className="text-xs" aria-label={`DANFE da nota ${number}`}>
            DANFE
          </DownloadLink>
          <DownloadLink href={`/notas/${id}/xml`} className="text-xs" aria-label={`XML da nota ${number}`}>
            XML
          </DownloadLink>
        </span>
      ),
  },
];

export default function Invoices(props: PageProps<"/empresas/[id]/notas">) {
  return (
    <Suspense fallback={<Loading />}>
      <InvoiceList {...props} />
    </Suspense>
  );
}

async function InvoiceList({ params, searchParams }: PageProps<"/empresas/[id]/notas">) {
  const [{ id }, query, user, view, client] = await Promise.all([params, searchParams, currentUser(), currentListView(), api()]);
  const period = monthFromQuery(query);
  const search = queryText(query, "search");
  const status = STATUSES.find((option) => option === query.status);
  const result = load(
    await client.GET("/api/companies/{companyId}/invoices", {
      params: { path: { companyId: id }, query: { period, status, search: search || undefined, page: pageFromQuery(query) } },
    }),
  );
  const filtered = search !== "" || status !== undefined;

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-4">
        <KindLinks companyId={id} current="notas" period={period} />
        {result.items.length > 0 && <ViewPicker view={view} />}
      </div>
      <div className="flex flex-wrap items-end justify-between gap-4">
        <ListFilters period={period} search={search} searchHint="Número, cliente ou chave">
          <FilterSelect
            label="Situação"
            name="status"
            value={status ?? ""}
            all="Todas"
            options={STATUSES.map((value) => ({ value, label: INVOICE_STATUS[value].label }))}
          />
        </ListFilters>
        {user?.writes("INVOICING") && <LinkButton href={`/empresas/${id}/notas/nova`}>Emitir NF-e</LinkButton>}
      </div>
      {result.items.length === 0 ? (
        <EmptyState>
          {filtered ? `Nenhuma nota de ${monthLabel(period)} com esse filtro. Limpe a busca ou troque a situação.` : `Nenhuma NF-e emitida em ${monthLabel(period)}.`}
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
