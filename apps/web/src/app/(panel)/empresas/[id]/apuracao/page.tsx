import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, load, type Schemas } from "@/lib/api/client";
import { getCompany } from "@/lib/company";
import { count, formatDate, formatDateTime, formatTaxId, money, monthLabel } from "@/lib/format";
import { activityLabel } from "@/lib/labels";
import { monthFromQuery } from "@/lib/period";
import { currentUser } from "@/lib/session";
import { MonthPicker } from "@/components/month-picker";
import { Alert, AmountRow, Badge, Card, Loading, Table } from "@/components/ui";
import { CloseMonth, ReopenMonth } from "./month-actions";

export const metadata: Metadata = { title: "Apuração" };

type TaxPeriod = Schemas["TaxPeriodView"];

export default function TaxPeriodPage(props: PageProps<"/empresas/[id]/apuracao">) {
  return (
    <Suspense fallback={<Loading />}>
      <Content {...props} />
    </Suspense>
  );
}

async function Content({ params, searchParams }: PageProps<"/empresas/[id]/apuracao">) {
  const [{ id }, query, user, client] = await Promise.all([params, searchParams, currentUser(), api()]);
  const period = monthFromQuery(query);
  const [company, month] = await Promise.all([
    getCompany(id),
    client.GET("/api/companies/{companyId}/tax-periods/{period}", { params: { path: { companyId: id, period } } }).then(load),
  ]);
  const simplified = company.regime === "SIMPLIFIED";
  const label = monthLabel(period);

  return (
    <div className="space-y-6">
      <MonthPicker value={period} />

      <div className="flex flex-wrap items-center gap-3 text-sm">
        <Badge tone={month.status === "CLOSED" ? "neutral" : "positive"}>{month.status === "CLOSED" ? "Fechado" : "Aberto"}</Badge>
        <span className="text-muted">
          {count(month.documentCount, "documento", "documentos")}
          {month.closedAt && ` · fechado em ${formatDateTime(month.closedAt)}`}
          {month.dueOn && ` · vence em ${formatDate(month.dueOn)}`}
        </span>
      </div>

      <Notices companyId={id} month={month} simplified={simplified} />

      {simplified ? <SimplifiedSummary month={month} /> : <RegularSummary month={month} />}

      {!simplified && month.collected && month.cbsPayable > 0 && (
        <p className="text-sm">
          <Link href={`/empresas/${id}/receita?period=${period}`} className="font-medium text-link underline-offset-4 hover:underline">
            Gerar o DARF da CBS na Receita Federal
          </Link>
        </p>
      )}

      {month.companies && <Establishments companies={month.companies} currentId={id} />}

      {user?.writes("TAXES") && month.canClose && <CloseMonth companyId={id} period={period} label={label} pendingCredits={month.pendingCreditDocuments} />}
      {user?.writes("TAXES") && month.canReopen && <ReopenMonth companyId={id} period={period} label={label} />}

      {month.history.length > 0 && <History history={month.history} />}
    </div>
  );
}

function Notices({ companyId, month, simplified }: { companyId: string; month: TaxPeriod; simplified: boolean }) {
  const link = "font-medium underline underline-offset-2";
  return (
    <div className="space-y-3 empty:hidden">
      {!month.collected && !simplified && (
        <Alert tone="info" title="Neste mês não há CBS nem IBS a pagar.">
          Os valores são informativos. A cobrança começa em 01/03/2027, e nenhum crédito daqui passa para os meses seguintes.
        </Alert>
      )}
      {month.missingRates && (
        <Alert tone="warning" title="Falta a alíquota efetiva do mês.">
          {month.missingRates.map(activityLabel).join("; ")}.{" "}
          <Link href={`/empresas/${companyId}/simples?year=${month.period.slice(0, 4)}`} className={link}>
            Informar alíquotas
          </Link>
        </Alert>
      )}
      {month.pendingCreditDocuments > 0 && month.status === "OPEN" && (
        <Alert tone="warning" title={`${money(month.pendingCreditCbs + month.pendingCreditIbs)} de crédito ainda fora da conta.`}>
          {count(month.pendingCreditDocuments, "compra espera", "compras esperam")} confirmação.{" "}
          <Link href={`/empresas/${companyId}/creditos?period=${month.period}`} className={link}>
            Conferir créditos
          </Link>
        </Alert>
      )}
      {month.previousOpen && (
        <Alert tone="info" title={`Feche antes ${monthLabel(month.previousOpen)}.`}>
          Os meses fecham em ordem, porque o crédito que sobra de um entra no seguinte.{" "}
          <Link href={`?period=${month.previousOpen}`} className={link}>
            Ir para {monthLabel(month.previousOpen)}
          </Link>
        </Alert>
      )}
    </div>
  );
}

function RegularSummary({ month }: { month: TaxPeriod }) {
  return (
    <div className="grid gap-6 md:grid-cols-2">
      <TaxCard
        title="CBS (federal)"
        debit={month.debitCbs}
        credit={month.creditCbs}
        carried={month.carriedCbs}
        payable={month.cbsPayable}
        balance={month.cbsCreditBalance}
        collected={month.collected}
      />
      <TaxCard
        title="IBS (estados e municípios)"
        debit={month.debitIbs}
        credit={month.creditIbs}
        carried={month.carriedIbs}
        payable={month.ibsPayable}
        balance={month.ibsCreditBalance}
        collected={month.collected}
      />
      {month.selectiveTax > 0 && (
        <Card title="Imposto Seletivo" className="md:col-span-2">
          <dl className="text-sm">
            <AmountRow label="Devido nas vendas">{money(month.selectiveTax)}</AmountRow>
          </dl>
          <p className="mt-2 text-sm text-muted">Não gera crédito: o que foi pago nas compras entra no custo da mercadoria.</p>
        </Card>
      )}
    </div>
  );
}

type TaxCardProps = { title: string; debit: number; credit: number; carried: number; payable: number; balance: number; collected: boolean };

function TaxCard({ title, debit, credit, carried, payable, balance, collected }: TaxCardProps) {
  return (
    <Card title={title}>
      <dl className="space-y-2 text-sm">
        <AmountRow label="Débito das vendas">{money(debit)}</AmountRow>
        <AmountRow label="Crédito das compras confirmadas">{money(credit)}</AmountRow>
        <AmountRow label="Crédito que sobrou do mês anterior">{money(carried)}</AmountRow>
        <AmountRow label={collected ? "A pagar" : "A pagar, se já houvesse cobrança"} strong>
          {money(payable)}
        </AmountRow>
        {balance > 0 && (
          <AmountRow label={collected ? "Sobra para o mês seguinte" : "Crédito acima do débito"} tone="positive">
            {money(balance)}
          </AmountRow>
        )}
      </dl>
    </Card>
  );
}

/** No Simples a CBS e o IBS vão dentro da guia única: não há débito e crédito a compensar. */
function SimplifiedSummary({ month }: { month: TaxPeriod }) {
  return (
    <Card title="Guia única do Simples Nacional (DAS)">
      <dl className="space-y-2 text-sm">
        <AmountRow label="CBS das vendas, dentro da guia">{money(month.debitCbs)}</AmountRow>
        <AmountRow label="IBS das vendas, dentro da guia">{money(month.debitIbs)}</AmountRow>
        <AmountRow label="Guia do mês, pelas alíquotas efetivas informadas" strong>
          {money(month.simplifiedTax ?? 0)}
        </AmountRow>
      </dl>
      <p className="mt-3 max-w-[75ch] text-sm text-muted">Estimativa para conferência. O valor oficial é o do PGDAS-D, onde a guia é emitida.</p>
    </Card>
  );
}

function Establishments({ companies, currentId }: { companies: Schemas["TaxPeriodViewCompany"][]; currentId: string }) {
  return (
    <section className="space-y-3">
      <h2 className="text-sm font-semibold">Matriz e filiais</h2>
      <p className="max-w-[75ch] text-sm text-muted">A apuração soma todos os CNPJs da mesma raiz. Fechar ou reabrir aqui vale para todos.</p>
      <Table>
        <thead>
          <tr>
            <th>Estabelecimento</th>
            <th className="text-right">Documentos</th>
            <th className="text-right">Débito de CBS</th>
            <th className="text-right">Crédito de CBS</th>
            <th className="text-right">Débito de IBS</th>
            <th className="text-right">Crédito de IBS</th>
          </tr>
        </thead>
        <tbody>
          {companies.map((company) => (
            <tr key={company.id}>
              <td>
                {company.id === currentId ? (
                  <span className="font-medium">{company.legalName}</span>
                ) : (
                  <Link href={`/empresas/${company.id}/notas`} className="text-link underline-offset-4 hover:underline">
                    {company.legalName}
                  </Link>
                )}
                <span className="block font-mono text-xs text-muted">{formatTaxId(company.taxId)}</span>
              </td>
              <td className="tabular text-right">{company.documents}</td>
              <td className="tabular text-right">{money(company.debitCbs)}</td>
              <td className="tabular text-right">{money(company.creditCbs)}</td>
              <td className="tabular text-right">{money(company.debitIbs)}</td>
              <td className="tabular text-right">{money(company.creditIbs)}</td>
            </tr>
          ))}
        </tbody>
      </Table>
    </section>
  );
}

function History({ history }: { history: TaxPeriod["history"] }) {
  return (
    <Card title="Fechamentos deste mês">
      <ol className="space-y-3 text-sm">
        {history.map((closing) => (
          <li key={closing.id}>
            <p>
              Fechado em <span className="tabular">{formatDateTime(closing.closedAt)}</span> por {closing.closedBy}
            </p>
            {closing.reopenedAt && (
              <p className="text-muted">
                Reaberto em <span className="tabular">{formatDateTime(closing.reopenedAt)}</span> por {closing.reopenedBy}: {closing.reopenReason}
              </p>
            )}
          </li>
        ))}
      </ol>
    </Card>
  );
}
