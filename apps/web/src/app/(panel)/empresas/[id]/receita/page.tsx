import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, load, loadOrNull, type Schemas } from "@/lib/api/client";
import { readAccessKey } from "@/lib/access-key";
import { COLLECTION_START, currentMonth, formatDate, formatDateTime, formatTaxId, money, monthLabel } from "@/lib/format";
import { AUTHORITY_REQUEST, AUTHORITY_REQUEST_STATUS, COMPARISON, CREDIT_STATUS, documentModel } from "@/lib/labels";
import { monthFromQuery, pageFromQuery, type Query } from "@/lib/period";
import { currentUser } from "@/lib/session";
import { CopyButton } from "@/components/copy-button";
import { Pagination } from "@/components/pagination";
import { RefreshWhileWaiting } from "@/components/refresh-while-waiting";
import { Alert, AmountRow, Badge, Card, cx, EmptyState, Loading, SectionTitle, Table } from "@/components/ui";
import { CredentialCard } from "./credential-card";
import { RequestPaymentSlip, RequestStatement } from "./request-forms";

export const metadata: Metadata = { title: "Receita Federal" };

type Request = Schemas["AuthorityRequestView"];
type Compared = Schemas["StatementCheckComparedDocument"];
type Outcome = Compared["outcome"];
type Side = "PURCHASE" | "SALE";

const OUTCOMES = ["MISSING_HERE", "DIFFERENT", "MISSING_THERE", "MATCHED"] as const satisfies readonly Outcome[];

export default function TaxAuthority(props: PageProps<"/empresas/[id]/receita">) {
  return (
    <div className="space-y-6">
      <SectionTitle subtitle="Compara, nota a nota, o que a Receita apurou de CBS com o que está registrado aqui.">Receita Federal</SectionTitle>
      <Suspense fallback={<Loading />}>
        <Content {...props} />
      </Suspense>
    </div>
  );
}

async function Content({ params, searchParams }: PageProps<"/empresas/[id]/receita">) {
  const [{ id }, query, user, client] = await Promise.all([params, searchParams, currentUser(), api()]);
  const side: Side = query.type === "SALE" ? "SALE" : "PURCHASE";
  const outcome = OUTCOMES.find((option) => option === query.outcome);
  const path = { companyId: id };
  const [credential, requests, comparison] = await Promise.all([
    client.GET("/api/companies/{companyId}/authority-credential", { params: { path } }).then((result) => loadOrNull(result, "REC-001")),
    client.GET("/api/companies/{companyId}/authority-requests", { params: { path } }).then(load),
    client
      .GET("/api/companies/{companyId}/authority-comparison", { params: { path, query: { type: side, outcome, page: pageFromQuery(query) } } })
      .then(load),
  ]);
  const running = requests.filter((request) => request.status === "REQUESTED" || request.status === "WAITING");
  const canRequest = user?.writes("TAXES") ?? false;
  const canStore = user?.writes("CREDENTIALS") ?? false;
  const kind = side === "PURCHASE" ? "CREDITS" : "DEBITS";

  if (!credential && requests.length === 0) {
    return <CredentialCard companyId={id} credential={null} readOnly={!canStore} />;
  }
  return (
    <>
      {running.length > 0 && <RefreshWhileWaiting />}
      {credential?.simulated && (
        <Alert tone="info" title="Demonstração, sem conversa com a Receita.">
          O extrato é montado com as notas registradas aqui, e o DARF não pode ser pago.
        </Alert>
      )}

      <section className="space-y-4">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <SideTabs side={side} />
          {canRequest && credential && <RequestStatement key={kind} companyId={id} kind={kind} running={running.some((request) => request.kind === kind)} />}
        </div>
        <Comparison companyId={id} side={side} outcome={outcome} comparison={comparison} query={query} />
      </section>

      {canRequest && credential && currentMonth() >= COLLECTION_START && (
        <Card title="DARF da CBS">
          <RequestPaymentSlip companyId={id} period={slipPeriod(query)} minPeriod={COLLECTION_START} maxPeriod={currentMonth()} />
        </Card>
      )}

      {requests.length > 0 && <Requests requests={requests} />}

      <CredentialCard companyId={id} credential={credential} readOnly={!canStore} />
    </>
  );
}

/** O mês pedido na URL, dentro do que a Receita aceita. */
function slipPeriod(query: Query) {
  const period = monthFromQuery(query);
  return period < COLLECTION_START ? COLLECTION_START : period > currentMonth() ? currentMonth() : period;
}

function SideTabs({ side }: { side: Side }) {
  const options: { value: Side; label: string }[] = [
    { value: "PURCHASE", label: "Compras" },
    { value: "SALE", label: "Vendas" },
  ];
  return (
    <nav aria-label="Notas conferidas" className="flex gap-1 rounded-full border border-line bg-surface p-1 text-sm">
      {options.map((option) => (
        <Link
          key={option.value}
          href={`?type=${option.value}`}
          aria-current={option.value === side ? "page" : undefined}
          className={cx("rounded-full px-4 py-1.5 transition-colors", option.value === side ? "bg-raised font-medium text-ink" : "text-muted hover:text-ink")}
        >
          {option.label}
        </Link>
      ))}
    </nav>
  );
}

function Comparison({
  companyId,
  side,
  outcome,
  comparison,
  query,
}: {
  companyId: string;
  side: Side;
  outcome?: Outcome;
  comparison: Schemas["StatementCheckComparison"];
  query: Query;
}) {
  if (!comparison.generatedAt) {
    return <EmptyState>A Receita ainda não mandou o extrato de {side === "PURCHASE" ? "compras" : "vendas"} desta empresa. Ele costuma chegar em alguns minutos.</EmptyState>;
  }
  const everything = OUTCOMES.reduce((sum, option) => sum + comparison.counts[option], 0);
  return (
    <>
      <p className="text-sm text-muted">Extrato que a Receita gerou em {formatDateTime(comparison.generatedAt)}.</p>
      <ul className="flex flex-wrap gap-2 text-sm">
        <OutcomeFilter side={side} active={!outcome} label="Todas" total={everything} />
        {OUTCOMES.map((option) => (
          <OutcomeFilter key={option} side={side} value={option} active={outcome === option} label={COMPARISON[option].label} total={comparison.counts[option]} />
        ))}
      </ul>
      {outcome && <p className="max-w-[75ch] text-sm text-muted">{COMPARISON[outcome].advice[side]}</p>}
      {comparison.items.length === 0 ? (
        <EmptyState>{outcome ? `Nenhuma nota em "${COMPARISON[outcome].label}".` : "Nem a Receita nem o Razão têm notas para conferir."}</EmptyState>
      ) : (
        <Table>
          <thead>
            <tr>
              <th>Nota</th>
              <th>{side === "PURCHASE" ? "Fornecedor" : "Cliente"}</th>
              <th>Emitida em</th>
              <th className="text-right">CBS no Razão</th>
              <th className="text-right">CBS na Receita</th>
              <th className="text-right">{side === "PURCHASE" ? "Já liberada" : "Já paga"}</th>
              <th>Resultado</th>
            </tr>
          </thead>
          <tbody>
            {comparison.items.map((item) => (
              <ComparedRow key={item.accessKey} companyId={companyId} side={side} item={item} />
            ))}
          </tbody>
        </Table>
      )}
      <Pagination {...comparison} query={query} />
    </>
  );
}

function OutcomeFilter({ side, value, active, label, total }: { side: Side; value?: Outcome; active: boolean; label: string; total: number }) {
  return (
    <li>
      <Link
        href={`?type=${side}${value ? `&outcome=${value}` : ""}`}
        aria-current={active ? "true" : undefined}
        className={cx(
          "inline-flex items-center gap-2 rounded-full border px-3 py-1 transition-colors",
          active ? "border-link font-medium text-ink" : "border-line text-muted hover:border-line-strong hover:text-ink",
        )}
      >
        {label} <span className="tabular">{total}</span>
      </Link>
    </li>
  );
}

function ComparedRow({ companyId, side, item }: { companyId: string; side: Side; item: Compared }) {
  const key = readAccessKey(item.accessKey);
  const name = [item.model && documentModel(item.model), item.number ?? key?.number].filter(Boolean).join(" ") || "Nota";
  // Na compra que só a Receita tem, a chave diz quem emitiu. Na venda, quem emitiu é a própria empresa.
  const issuer = side === "PURCHASE" && key ? formatTaxId(key.issuer) : null;
  return (
    <tr>
      <td>
        {item.documentId ? (
          <Link href={`/empresas/${companyId}/documentos/${item.documentId}`} className="font-medium whitespace-nowrap text-link underline-offset-4 hover:underline">
            {name}
          </Link>
        ) : (
          <>
            <span className="font-medium whitespace-nowrap">{name}</span>
            <span className="block font-mono text-xs break-all text-muted">{item.accessKey}</span>
          </>
        )}
      </td>
      <td>
        {item.counterpartyName ?? (issuer ? null : <span className="text-muted">Não informado</span>)}
        {issuer && <span className="block font-mono text-xs text-muted">{issuer}</span>}
      </td>
      <td className="tabular whitespace-nowrap">{formatDate(item.issuedAt)}</td>
      <td className="tabular text-right">{money(item.cbs)}</td>
      <td className="tabular text-right">{money(item.assessed)}</td>
      <td className="tabular text-right">{money(item.settled)}</td>
      <td>
        <span className="flex flex-wrap gap-1">
          <Badge tone={COMPARISON[item.outcome].tone}>{COMPARISON[item.outcome].label}</Badge>
          {item.creditStatus && item.creditStatus !== "NONE" && <Badge tone={CREDIT_STATUS[item.creditStatus].tone}>{CREDIT_STATUS[item.creditStatus].label}</Badge>}
        </span>
      </td>
    </tr>
  );
}

function Requests({ requests }: { requests: Request[] }) {
  return (
    <Card title="Pedidos à Receita">
      <ol className="divide-y divide-line text-sm">
        {requests.map((request) => (
          <li key={request.id} className="space-y-3 py-3 first:pt-0 last:pb-0">
            <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
              <span className="font-medium">
                {AUTHORITY_REQUEST[request.kind]}
                {request.period && ` de ${monthLabel(request.period)}`}
              </span>
              <Badge tone={AUTHORITY_REQUEST_STATUS[request.status].tone}>{AUTHORITY_REQUEST_STATUS[request.status].label}</Badge>
              <span className="text-muted">
                {formatDateTime(request.requestedAt)}, {request.requestedBy === "system" ? "conferência diária" : request.requestedBy}
              </span>
            </div>
            <RequestResult request={request} />
          </li>
        ))}
      </ol>
    </Card>
  );
}

function RequestResult({ request }: { request: Request }) {
  if (request.status === "FAILED") {
    return (
      <p className="max-w-[75ch] text-danger">
        {request.errorMessage ?? "A Receita não disse o motivo."} <span className="font-mono text-xs">{request.errorCode}</span>
      </p>
    );
  }
  if (request.slip) return <PaymentSlip slip={request.slip} />;
  if (request.documents === undefined) return null;
  return (
    <p className="tabular text-muted">
      {request.documents === 1 ? "1 linha" : `${request.documents} linhas`} no extrato
      {request.kind === "CREDITS" && `, ${request.confirmedCredits === 1 ? "1 crédito confirmado" : `${request.confirmedCredits} créditos confirmados`}`}
    </p>
  );
}

function PaymentSlip({ slip }: { slip: Schemas["AuthorityFilesPaymentSlip"] }) {
  return (
    <div className="max-w-xl space-y-4 rounded-field bg-well p-4">
      <dl className="space-y-1.5">
        <AmountRow label="CBS">{money(slip.principal)}</AmountRow>
        {slip.penalty > 0 && <AmountRow label="Multa">{money(slip.penalty)}</AmountRow>}
        {slip.interest > 0 && <AmountRow label="Juros">{money(slip.interest)}</AmountRow>}
        <AmountRow label={slip.payUntil ? `Pagar até ${formatDate(slip.payUntil)}` : "Total"} strong>
          {money(slip.total)}
        </AmountRow>
      </dl>
      {[
        { label: "Pix copia e cola", value: slip.pixCode, action: "Copiar Pix" },
        { label: "Código de barras", value: slip.barcode, action: "Copiar código" },
      ].map(
        ({ label, value, action }) =>
          value && (
            <div key={label} className="flex flex-wrap items-center justify-between gap-3">
              <div className="min-w-0 flex-1">
                <p className="text-xs text-muted">{label}</p>
                <p className="font-mono text-xs break-all">{value}</p>
              </div>
              <CopyButton text={value}>{action}</CopyButton>
            </div>
          ),
      )}
      {slip.pdfUrl && (
        <a href={slip.pdfUrl} target="_blank" rel="noreferrer" className="inline-block font-medium text-link underline-offset-4 hover:underline">
          Abrir o PDF do DARF
        </a>
      )}
    </div>
  );
}
