import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Suspense, type ReactNode } from "react";
import { api, load, type Schemas } from "@/lib/api/client";
import { formatDateTime, formatTaxId, money, monthLabel } from "@/lib/format";
import { EVENT_KIND, EVENT_STATUS, INVOICE_STATUS } from "@/lib/labels";
import { currentUser } from "@/lib/session";
import { RefreshWhileWaiting } from "@/components/refresh-while-waiting";
import { Alert, BackLink, Badge, Card, DownloadLink, Fact, Facts, HiddenHeader, Loading, Table } from "@/components/ui";
import { TaxedItems } from "../../taxed-items";
import { InvoiceEvents } from "./invoice-events";

export const metadata: Metadata = { title: "NF-e" };

type Invoice = Schemas["InvoiceView"];

export default function InvoiceDetail(props: PageProps<"/empresas/[id]/notas/[invoiceId]">) {
  return (
    <Suspense fallback={<Loading rows={6} />}>
      <Content {...props} />
    </Suspense>
  );
}

async function Content({ params }: PageProps<"/empresas/[id]/notas/[invoiceId]">) {
  const [{ id, invoiceId }, user, client] = await Promise.all([params, currentUser(), api()]);
  const invoice = load(await client.GET("/api/invoices/{id}", { params: { path: { id: invoiceId } } }));
  // A rota da API é só pela nota: confere se ela é mesmo da empresa aberta.
  if (invoice.companyId !== id) notFound();

  // Os tributos por item ficam no documento fiscal que a autorização registrou.
  const [document, profiles] = await Promise.all([
    invoice.taxDocumentId && user?.reads("DOCUMENTS") ? client.GET("/api/documents/{id}", { params: { path: { id: invoice.taxDocumentId } } }).then(load) : null,
    client.GET("/api/invoice-profiles").then(load),
  ]);
  const profile = profiles.find((candidate) => candidate.id === invoice.profileId);
  const events = invoice.events ?? [];
  const waiting = invoice.status === "PENDING" || invoice.status === "CANCELLING" || events.some((event) => event.status === "PENDING");
  const issued = invoice.status !== "PENDING" && invoice.status !== "REJECTED";
  const { label, tone } = INVOICE_STATUS[invoice.status];

  return (
    <div className="space-y-6">
      {waiting && <RefreshWhileWaiting />}
      <BackLink href={`/empresas/${id}/notas?period=${invoice.period}`}>Notas de {monthLabel(invoice.period)}</BackLink>

      <div className="flex flex-wrap items-center gap-2">
        <h2 className="mr-1 text-base font-semibold">
          NF-e nº {invoice.number}, série {invoice.series}
        </h2>
        <Badge tone={tone}>{label}</Badge>
        {invoice.environment === "TEST" && <Badge tone="warning">Homologação</Badge>}
        {issued && (
          <span className="ml-auto flex gap-4">
            <DownloadLink href={`/notas/${invoice.id}/danfe`} target="_blank">
              Abrir DANFE
            </DownloadLink>
            <DownloadLink href={`/notas/${invoice.id}/xml`}>Baixar XML</DownloadLink>
          </span>
        )}
      </div>

      <StatusNotice invoice={invoice} />

      <Card>
        <Facts>
          <Fact label="Cliente" wide>
            {invoice.recipient.name}
            <span className="block font-mono text-xs text-muted">{formatTaxId(invoice.recipient.taxId)}</span>
          </Fact>
          <Fact label="Emitida em">{formatDateTime(invoice.issuedAt)}</Fact>
          <Fact label="Autorizada em">{formatDateTime(invoice.authorizedAt)}</Fact>
          <Fact label="Chave de acesso" wide>
            <span className="font-mono text-xs break-all">{invoice.accessKey}</span>
          </Fact>
          <Fact label="Protocolo">
            <span className="font-mono text-xs">{invoice.protocol ?? "—"}</span>
          </Fact>
          <Fact label="Perfil de emissão">
            {profile ? (
              <Link href={`/perfis/${profile.id}`} className="text-link underline-offset-4 hover:underline">
                {profile.name}
              </Link>
            ) : (
              "Perfil removido"
            )}
          </Fact>
          <Fact label="Valor da nota">
            <strong className="font-semibold">{money(invoice.totalAmount)}</strong>
          </Fact>
          <Fact label="CBS">{money(invoice.cbs)}</Fact>
          <Fact label="IBS">{money(invoice.ibs)}</Fact>
          {document && (
            <Fact label="Registro contábil">
              <Link href={`/empresas/${id}/documentos/${document.id}`} className="text-link underline-offset-4 hover:underline">
                Documento de venda
              </Link>
            </Fact>
          )}
        </Facts>
      </Card>

      {document?.items && <TaxedItems items={document.items} ownRates={document.simulatedCalculation} />}
      {events.length > 0 && <EventTable invoiceId={invoice.id} events={events} />}
      {user?.writes("INVOICING") && invoice.status === "AUTHORIZED" && !waiting && (
        <InvoiceEvents key={events.length} invoiceId={invoice.id} number={invoice.number} total={money(invoice.totalAmount)} />
      )}
    </div>
  );
}

function StatusNotice({ invoice }: { invoice: Invoice }): ReactNode {
  const reason = [invoice.statusCode, invoice.statusReason].filter(Boolean).join(" · ");
  switch (invoice.status) {
    case "PENDING":
      return (
        <Alert tone="warning" title="A SEFAZ ainda não respondeu.">
          Não emita de novo: o Razão continua consultando e esta página se atualiza sozinha.{reason && ` Última resposta: ${reason}.`}
        </Alert>
      );
    case "REJECTED":
      return (
        <Alert title="A SEFAZ recusou esta nota, e ela não vale.">
          {reason && <>{reason}. </>}Corrija o que ela apontou e emita outra.
        </Alert>
      );
    case "CANCELLING":
      return (
        <Alert tone="warning" title="O cancelamento espera a SEFAZ.">
          Até ela responder, a nota continua valendo. Esta página se atualiza sozinha.
        </Alert>
      );
    case "CANCELLED":
      return (
        <Alert tone="info" title={`Nota cancelada em ${formatDateTime(invoice.cancelledAt)}.`}>
          O lançamento contábil foi estornado, e a venda saiu da apuração.
        </Alert>
      );
    case "AUTHORIZED":
      return null;
  }
}

function EventTable({ invoiceId, events }: { invoiceId: string; events: Schemas["InvoiceEventView"][] }) {
  return (
    <section className="space-y-3">
      <h3 className="text-sm font-semibold">Cancelamento e cartas de correção</h3>
      <Table>
        <thead>
          <tr>
            <th>Pedido</th>
            <th>Texto</th>
            <th>Feito por</th>
            <th>Situação</th>
            <HiddenHeader>Arquivo</HiddenHeader>
          </tr>
        </thead>
        <tbody>
          {events.map((event) => (
            <tr key={event.id} className="align-top">
              <td className="whitespace-nowrap">
                {EVENT_KIND[event.kind]}
                {event.kind === "CORRECTION" && ` ${event.sequence}`}
              </td>
              <td className="max-w-[45ch] break-words">{event.text}</td>
              <td className="whitespace-nowrap">
                {event.requestedBy}
                <span className="tabular block text-xs text-muted">{formatDateTime(event.requestedAt)}</span>
              </td>
              <td>
                <Badge tone={EVENT_STATUS[event.status].tone}>{EVENT_STATUS[event.status].label}</Badge>
                {event.status === "REJECTED" && (
                  <span className="mt-1 block text-xs text-muted">{[event.statusCode, event.statusReason].filter(Boolean).join(" · ")}</span>
                )}
              </td>
              <td className="text-right">
                {event.status === "REGISTERED" && (
                  <DownloadLink href={`/notas/${invoiceId}/eventos/${event.id}`} className="text-xs" aria-label={`XML: ${EVENT_KIND[event.kind]} ${event.sequence}`}>
                    XML
                  </DownloadLink>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </Table>
    </section>
  );
}
