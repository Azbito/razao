import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, load, type Schemas } from "@/lib/api/client";
import { currentListView } from "@/lib/current-list-view";
import { formatDateTime, formatTaxId, money, monthLabel } from "@/lib/format";
import { CREDIT_STATUS, documentModel, OPERATION } from "@/lib/labels";
import { monthFromQuery, pageFromQuery, queryText } from "@/lib/period";
import { currentUser } from "@/lib/session";
import { FilterSelect, ListFilters } from "@/components/list-filters";
import { Pagination } from "@/components/pagination";
import { RecordList, type Column } from "@/components/record-list";
import { Badge, EmptyState, LinkButton, Loading } from "@/components/ui";
import { ViewPicker } from "@/components/view-picker";

export const metadata: Metadata = { title: "Documentos fiscais" };

type TaxDocument = Schemas["TaxDocumentView"];
const TYPES = ["PURCHASE", "SALE"] as const satisfies readonly TaxDocument["type"][];
const STATUSES = ["ACTIVE", "CANCELLED"] as const satisfies readonly TaxDocument["status"][];

/** Na compra, o que importa é se o crédito já conta. */
function documentStatus({ status, type, credit }: TaxDocument) {
  if (status === "CANCELLED") return <Badge tone="neutral">Cancelado</Badge>;
  if (type === "PURCHASE") return <Badge tone={CREDIT_STATUS[credit.status].tone}>{CREDIT_STATUS[credit.status].label}</Badge>;
  return <Badge tone="positive">Ativo</Badge>;
}

const columns = (companyId: string): Column<TaxDocument>[] => [
  {
    label: "Documento",
    slot: "title",
    className: "whitespace-nowrap",
    cell: ({ id, model, number, type }) => (
      <>
        <Link href={`/empresas/${companyId}/documentos/${id}`} className="font-medium text-link underline-offset-4 hover:underline">
          {documentModel(model)} {number}
        </Link>
        <span className="mt-1 block">
          <Badge tone={OPERATION[type].tone}>{OPERATION[type].label}</Badge>
        </span>
      </>
    ),
  },
  {
    label: "Fornecedor ou cliente",
    slot: "lead",
    cell: ({ counterparty }) => (
      <>
        {counterparty?.name ?? <span className="text-muted">Não informado</span>}
        {counterparty?.taxId && <span className="block font-mono text-xs text-muted">{formatTaxId(counterparty.taxId)}</span>}
      </>
    ),
  },
  { label: "Emitido em", className: "tabular whitespace-nowrap", cell: ({ issuedAt }) => formatDateTime(issuedAt) },
  { label: "Total", numeric: true, cell: ({ totalAmount }) => money(totalAmount) },
  { label: "CBS", numeric: true, cell: ({ cbs }) => money(cbs) },
  { label: "IBS", numeric: true, cell: ({ ibsState, ibsCity }) => money(ibsState + ibsCity) },
  { label: "Situação", slot: "status", cell: documentStatus },
];

export default function Documents(props: PageProps<"/empresas/[id]/documentos">) {
  return (
    <Suspense fallback={<Loading />}>
      <DocumentList {...props} />
    </Suspense>
  );
}

async function DocumentList({ params, searchParams }: PageProps<"/empresas/[id]/documentos">) {
  const [{ id }, query, user, view, client] = await Promise.all([params, searchParams, currentUser(), currentListView(), api()]);
  const period = monthFromQuery(query);
  const search = queryText(query, "search");
  const type = TYPES.find((option) => option === query.type);
  const status = STATUSES.find((option) => option === query.status);
  const result = load(
    await client.GET("/api/companies/{companyId}/documents", {
      params: { path: { companyId: id }, query: { period, type, status, search: search || undefined, page: pageFromQuery(query) } },
    }),
  );
  const filtered = search !== "" || type !== undefined || status !== undefined;

  return (
    <div className="space-y-4">
      <ListFilters period={period} search={search} searchHint="Número, fornecedor ou chave">
        <FilterSelect label="Operação" name="type" value={type ?? ""} all="Todas" options={TYPES.map((value) => ({ value, label: OPERATION[value].label }))} />
        <FilterSelect
          label="Situação"
          name="status"
          value={status ?? ""}
          all="Todas"
          options={[
            { value: "ACTIVE", label: "Ativos" },
            { value: "CANCELLED", label: "Cancelados" },
          ]}
        />
      </ListFilters>
      <div className="flex flex-wrap items-center gap-4">
        {user?.writes("DOCUMENTS") && (
          <div className="flex flex-wrap gap-2">
            <LinkButton href={`/empresas/${id}/documentos/novo`} variant="secondary">
              Digitar documento
            </LinkButton>
            <LinkButton href={`/empresas/${id}/documentos/importar`}>Importar XML</LinkButton>
          </div>
        )}
        {result.items.length > 0 && <ViewPicker view={view} />}
      </div>
      {result.items.length === 0 ? (
        <EmptyState>
          {filtered
            ? `Nenhum documento de ${monthLabel(period)} com esse filtro. Limpe a busca ou troque a situação.`
            : `Nenhum documento em ${monthLabel(period)}. As NF-e emitidas aqui entram sozinhas; as compras entram pelo XML.`}
        </EmptyState>
      ) : (
        <>
          <RecordList view={view} items={result.items} itemKey={(document) => document.id} columns={columns(id)} />
          <Pagination {...result} query={query} />
        </>
      )}
    </div>
  );
}
