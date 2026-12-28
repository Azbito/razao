import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import { api, load, type Schemas } from "@/lib/api/client";
import { formatDate, formatDateTime, formatTaxId, money, monthLabel } from "@/lib/format";
import { CREDIT_STATUS, DOCUMENT_SOURCE, documentModel, OPERATION } from "@/lib/labels";
import { queryText } from "@/lib/period";
import { currentUser } from "@/lib/session";
import { Alert, BackLink, Badge, Card, DownloadLink, Fact, Facts, Loading } from "@/components/ui";
import { TaxedItems } from "../../taxed-items";
import { DocumentActions } from "./document-actions";

export const metadata: Metadata = { title: "Documento fiscal" };

type TaxDocument = Schemas["TaxDocumentView"];

export default function DocumentDetail(props: PageProps<"/empresas/[id]/documentos/[documentId]">) {
  return (
    <Suspense fallback={<Loading rows={6} />}>
      <Content {...props} />
    </Suspense>
  );
}

async function Content({ params, searchParams }: PageProps<"/empresas/[id]/documentos/[documentId]">) {
  const [{ id, documentId }, query, user, client] = await Promise.all([params, searchParams, currentUser(), api()]);
  const document = load(await client.GET("/api/documents/{id}", { params: { path: { id: documentId } } }));
  // A rota da API é só pelo documento: confere se ele é mesmo da empresa aberta.
  if (document.companyId !== id) notFound();

  const cancelled = document.status === "CANCELLED";
  const purchase = document.type === "PURCHASE";
  return (
    <div className="space-y-6">
      <BackLink href={`/empresas/${id}/documentos?period=${document.period}`}>Documentos de {monthLabel(document.period)}</BackLink>

      {queryText(query, "registered") && !cancelled && <RegisteredNotice document={document} />}
      {cancelled && (
        <Alert tone="info" title={`Documento cancelado em ${formatDateTime(document.cancelledAt)}.`}>
          {document.cancelReason && <>Motivo: {document.cancelReason}. </>}O lançamento foi estornado, e ele não entra na apuração.
        </Alert>
      )}

      <div className="flex flex-wrap items-center gap-2">
        <h2 className="mr-1 text-base font-semibold">
          {documentModel(document.model)} nº {document.number}
          {document.series && `, série ${document.series}`}
        </h2>
        <Badge tone={OPERATION[document.type].tone}>{OPERATION[document.type].label}</Badge>
        {cancelled && <Badge>Cancelado</Badge>}
        {!cancelled && purchase && <Badge tone={CREDIT_STATUS[document.credit.status].tone}>{CREDIT_STATUS[document.credit.status].label}</Badge>}
        {document.source === "IMPORTED" && (
          <DownloadLink href={`/documentos/${document.id}/xml`} className="ml-auto">
            Baixar XML original
          </DownloadLink>
        )}
      </div>

      <Card>
        <Facts>
          <Fact label={purchase ? "Fornecedor" : "Cliente"} wide>
            {document.counterparty?.name ?? "Não informado"}
            {document.counterparty?.taxId && <span className="block font-mono text-xs text-muted">{formatTaxId(document.counterparty.taxId)}</span>}
          </Fact>
          <Fact label="Emitido em">{formatDateTime(document.issuedAt)}</Fact>
          <Fact label="Mês da apuração">{monthLabel(document.period)}</Fact>
          <Fact label="Chave de acesso" wide>
            {document.accessKey ? <span className="font-mono text-xs break-all">{document.accessKey}</span> : "Não informada"}
          </Fact>
          <Fact label="Origem">{DOCUMENT_SOURCE[document.source]}</Fact>
          <Fact label="Lançado em">{formatDate(document.postedOn)}</Fact>
        </Facts>
      </Card>

      <Amounts document={document} />
      {document.items && <TaxedItems items={document.items} ownRates={document.simulatedCalculation} />}

      <div className="flex flex-wrap items-center gap-x-6 gap-y-3">
        <Link href={`/empresas/${id}/historico?recordId=${document.id}`} className="text-sm text-link underline-offset-4 hover:underline">
          Ver quem mexeu neste documento
        </Link>
      </div>

      {user?.writes("DOCUMENTS") && !cancelled && (
        <DocumentActions
          documentId={document.id}
          number={document.number}
          total={money(document.totalAmount)}
          canCancel={document.source !== "ISSUED"}
          credit={purchase ? document.credit : null}
          creditsHref={`/empresas/${id}/creditos?period=${document.period}`}
        />
      )}
    </div>
  );
}

function RegisteredNotice({ document }: { document: TaxDocument }) {
  // Compra atrasada entra no primeiro mês aberto: a pessoa precisa saber que não foi no mês da nota.
  const issuedIn = document.issuedAt.slice(0, 7);
  return (
    <Alert tone="positive" title="Documento registrado.">
      {document.period === issuedIn
        ? "O lançamento contábil aparece em alguns segundos."
        : `${monthLabel(issuedIn)} já estava fechado, então a compra entrou em ${monthLabel(document.period)}.`}
    </Alert>
  );
}

/** O que não passa pela mão do fornecedor: quem paga desconta e recolhe. */
function Withheld({ document }: { document: TaxDocument }) {
  return (
    <>
      <Fact label="ISS retido">{money(document.issWithheld)}</Fact>
      <Fact label="Tributos federais retidos">{money(document.federalWithheld)}</Fact>
      <Fact label={document.type === "PURCHASE" ? "A pagar ao fornecedor" : "A receber do cliente"}>
        <strong className="font-semibold">{money(document.payableAmount)}</strong>
      </Fact>
    </>
  );
}

function Amounts({ document }: { document: TaxDocument }) {
  const { credit } = document;
  const oldTaxes = [
    { label: "ICMS", value: document.icms },
    { label: "PIS", value: document.pis },
    { label: "COFINS", value: document.cofins },
    { label: "IPI", value: document.ipi },
    { label: "ICMS-ST", value: document.icmsSt },
    { label: "ISS", value: document.iss },
  ].filter((tax) => tax.value > 0);
  return (
    <Card title="Valores">
      <Facts>
        <Fact label="Itens">{money(document.operationAmount)}</Fact>
        <Fact label="CBS">{money(document.cbs)}</Fact>
        <Fact label="IBS estadual e municipal">{money(document.ibsState + document.ibsCity)}</Fact>
        <Fact label="Imposto Seletivo">{money(document.selectiveTax)}</Fact>
        {oldTaxes.map((tax) => (
          <Fact key={tax.label} label={tax.label}>
            {money(tax.value)}
          </Fact>
        ))}
        <Fact label="Total do documento">
          <strong className="font-semibold">{money(document.totalAmount)}</strong>
        </Fact>
        {document.payableAmount !== document.totalAmount && <Withheld document={document} />}
        {credit.status === "CONFIRMED" && credit.period && (
          <Fact label="Crédito usado em" wide>
            {monthLabel(credit.period)}: CBS {money(credit.cbs)}, IBS {money(credit.ibs)}
            <span className="block text-xs text-muted">{credit.source === "TAX_AUTHORITY" ? "Conferido com a Receita" : "Confirmado pelo contador"}</span>
          </Fact>
        )}
      </Facts>
      {!document.taxesDue && (
        <p className="mt-4 max-w-[75ch] text-sm text-muted">CBS e IBS desta nota são só informativos: a cobrança começa em 01/03/2027.</p>
      )}
    </Card>
  );
}
