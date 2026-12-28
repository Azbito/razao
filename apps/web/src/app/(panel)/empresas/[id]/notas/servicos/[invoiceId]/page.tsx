import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Suspense, type ReactNode } from "react";
import { api, load, type Schemas } from "@/lib/api/client";
import { formatDate, formatDateTime, formatTaxId, money, monthLabel } from "@/lib/format";
import { SERVICE_INVOICE_STATUS } from "@/lib/labels";
import { currentUser } from "@/lib/session";
import { RefreshWhileWaiting } from "@/components/refresh-while-waiting";
import { Alert, BackLink, Badge, Card, DownloadLink, Fact, Facts, Loading } from "@/components/ui";
import { CancelInvoice } from "./cancel-invoice";

export const metadata: Metadata = { title: "NFS-e" };

type ServiceInvoice = Schemas["ServiceInvoiceView"];

export default function ServiceInvoiceDetail(props: PageProps<"/empresas/[id]/notas/servicos/[invoiceId]">) {
  return (
    <Suspense fallback={<Loading rows={6} />}>
      <Content {...props} />
    </Suspense>
  );
}

async function Content({ params }: PageProps<"/empresas/[id]/notas/servicos/[invoiceId]">) {
  const [{ id, invoiceId }, user, client] = await Promise.all([params, currentUser(), api()]);
  const [invoice, services] = await Promise.all([
    client.GET("/api/service-invoices/{id}", { params: { path: { id: invoiceId } } }).then(load),
    client.GET("/api/service-profiles").then(load),
  ]);
  // A rota da API é só pela nota: confere se ela é mesmo da empresa aberta.
  if (invoice.companyId !== id) notFound();
  const service = services.find((candidate) => candidate.id === invoice.profileId);
  const waiting = invoice.status === "PENDING" || invoice.status === "CANCELLING";
  const { label, tone } = SERVICE_INVOICE_STATUS[invoice.status];

  return (
    <div className="space-y-6">
      {waiting && <RefreshWhileWaiting />}
      <BackLink href={`/empresas/${id}/notas/servicos?period=${invoice.period}`}>Notas de serviço de {monthLabel(invoice.period)}</BackLink>

      <div className="flex flex-wrap items-center gap-2">
        <h2 className="mr-1 text-base font-semibold">
          {invoice.number ? `NFS-e nº ${invoice.number}` : `Declaração nº ${invoice.declarationNumber}, série ${invoice.series}`}
        </h2>
        <Badge tone={tone}>{label}</Badge>
        {invoice.environment === "TEST" && <Badge tone="warning">Teste, sem valor fiscal</Badge>}
        {invoice.number && (
          <span className="ml-auto flex gap-4">
            <DownloadLink href={`/nfse/${invoice.id}/danfse`} target="_blank">
              Abrir PDF
            </DownloadLink>
            <DownloadLink href={`/nfse/${invoice.id}/xml`}>Baixar XML</DownloadLink>
            {invoice.status === "CANCELLED" && <DownloadLink href={`/nfse/${invoice.id}/cancelamento`}>XML do cancelamento</DownloadLink>}
          </span>
        )}
      </div>

      <StatusNotice invoice={invoice} />
      {invoice.number && invoice.expectedIss !== undefined && invoice.expectedIss !== invoice.iss && (
        <Alert tone="warning" title={`O ISS saiu ${money(invoice.iss)}. A previsão era ${money(invoice.expectedIss)}.`}>
          Vale a alíquota que o município informou ao sistema nacional. Acerte o percentual{" "}
          {service ? (
            <Link className="font-medium underline underline-offset-2" href={`/servicos/${service.id}`}>
              no cadastro do serviço
            </Link>
          ) : (
            "no cadastro do serviço"
          )}{" "}
          para a próxima prévia bater.
        </Alert>
      )}

      <Card>
        <Facts>
          <Fact label="Cliente" wide>
            {invoice.customer.name}
            <span className="block font-mono text-xs text-muted">{formatTaxId(invoice.customer.taxId)}</span>
          </Fact>
          <Fact label="Data do serviço">{formatDate(invoice.competence)}</Fact>
          <Fact label="Autorizada em">{formatDateTime(invoice.authorizedAt)}</Fact>
          <Fact label="Descrição" wide>
            <span className="whitespace-pre-line">{invoice.description}</span>
          </Fact>
          <Fact label="Serviço cadastrado">
            {service ? (
              <Link href={`/servicos/${service.id}`} className="text-link underline-offset-4 hover:underline">
                {service.name}
              </Link>
            ) : (
              "Cadastro removido"
            )}
          </Fact>
          {invoice.number && (
            <Fact label="Declaração">
              nº {invoice.declarationNumber}, série {invoice.series}
            </Fact>
          )}
          {invoice.accessKey && (
            <Fact label="Chave de acesso" wide>
              <span className="font-mono text-xs break-all">{invoice.accessKey}</span>
            </Fact>
          )}
          {invoice.taxDocumentId && (
            <Fact label="Registro contábil">
              <Link href={`/empresas/${id}/documentos/${invoice.taxDocumentId}`} className="text-link underline-offset-4 hover:underline">
                Documento de venda
              </Link>
            </Fact>
          )}
        </Facts>
      </Card>

      <Card title={invoice.number ? "Valores" : "Valores previstos"}>
        <Facts>
          <Fact label="Serviço">{money(invoice.amount)}</Fact>
          <Fact label="ISS">{money(invoice.iss)}</Fact>
          <Fact label="CBS">{money(invoice.cbs)}</Fact>
          <Fact label="IBS">{money(invoice.ibs)}</Fact>
          <Fact label="Retido pelo cliente">{money(invoice.withheld)}</Fact>
          <Fact label="O cliente paga">
            <strong className="font-semibold">{money(invoice.netAmount)}</strong>
          </Fact>
        </Facts>
      </Card>

      {user?.writes("INVOICING") && invoice.status === "AUTHORIZED" && invoice.number && (
        <CancelInvoice invoiceId={invoice.id} number={invoice.number} amount={money(invoice.amount)} />
      )}
    </div>
  );
}

function StatusNotice({ invoice }: { invoice: ServiceInvoice }): ReactNode {
  const answer = [invoice.statusCode, invoice.statusReason].filter(Boolean).join(" · ");
  switch (invoice.status) {
    case "PENDING":
      return (
        <Alert tone="warning" title="O sistema nacional da NFS-e ainda não respondeu.">
          Não emita de novo: o Razão continua perguntando, e esta página se atualiza sozinha.
        </Alert>
      );
    case "REJECTED":
      return (
        <Alert title="O sistema nacional recusou esta nota, e ela não vale.">
          {answer && <>{answer}. </>}Corrija o que ele apontou e emita outra.
        </Alert>
      );
    case "CANCELLING":
      return (
        <Alert tone="warning" title="O cancelamento espera resposta.">
          Até ela chegar, a nota continua valendo. Esta página se atualiza sozinha.
        </Alert>
      );
    case "CANCELLED":
      return (
        <Alert tone="info" title={`Nota cancelada em ${formatDateTime(invoice.cancelledAt)}.`}>
          {invoice.cancelReason && <>Motivo: {invoice.cancelReason}. </>}
          {invoice.taxDocumentId && "O lançamento contábil foi estornado, e a venda saiu da apuração."}
        </Alert>
      );
    case "AUTHORIZED":
      // Pedido de cancelamento recusado: a nota segue valendo, e a pessoa precisa saber por quê.
      return answer ? (
        <Alert tone="warning" title="O cancelamento foi recusado. A nota continua valendo.">
          {answer}
        </Alert>
      ) : null;
  }
}
