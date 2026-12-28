import type { Metadata } from "next";
import { Suspense } from "react";
import { api, load } from "@/lib/api/client";
import { formatDate, money } from "@/lib/format";
import { periodFromQuery } from "@/lib/period";
import { PeriodPicker } from "@/components/period-picker";
import { Alert, EmptyState, Loading, Table } from "@/components/ui";

export const metadata: Metadata = { title: "Balancete" };

export default function TrialBalance(props: PageProps<"/empresas/[id]/balancete">) {
  return (
    <Suspense fallback={<Loading />}>
      <Content {...props} />
    </Suspense>
  );
}

async function Content({ params, searchParams }: PageProps<"/empresas/[id]/balancete">) {
  const [{ id }, query, client] = await Promise.all([params, searchParams, api()]);
  const period = periodFromQuery(query);
  const balance = load(await client.GET("/api/companies/{companyId}/trial-balance", { params: { path: { companyId: id }, query: period } }));
  return (
    <div className="space-y-4">
      <PeriodPicker period={period} />
      {!balance.balanced && (
        <Alert title="O balancete não fecha: débitos e créditos são diferentes.">Isso não deveria acontecer. Avise o suporte com o período consultado.</Alert>
      )}
      {balance.accounts.length === 0 ? (
        <EmptyState>
          Nenhuma conta com saldo ou movimento de {formatDate(period.from)} a {formatDate(period.to)}.
        </EmptyState>
      ) : (
        <Table>
          <thead>
            <tr>
              <th>Conta</th>
              <th className="text-right">Saldo anterior</th>
              <th className="text-right">Débitos</th>
              <th className="text-right">Créditos</th>
              <th className="text-right">Saldo final</th>
            </tr>
          </thead>
          <tbody>
            {balance.accounts.map((line) => (
              <tr key={line.account}>
                <td>
                  <span className="mr-2 font-mono text-xs text-muted">{line.account}</span>
                  {line.name}
                </td>
                <td className="tabular text-right">{money(line.openingBalance)}</td>
                <td className="tabular text-right">{money(line.debits)}</td>
                <td className="tabular text-right">{money(line.credits)}</td>
                <td className="tabular text-right font-medium">{money(line.closingBalance)}</td>
              </tr>
            ))}
            <tr className="bg-well font-medium">
              <td>Totais</td>
              <td />
              <td className="tabular text-right">{money(balance.totalDebits)}</td>
              <td className="tabular text-right">{money(balance.totalCredits)}</td>
              <td />
            </tr>
          </tbody>
        </Table>
      )}
    </div>
  );
}
