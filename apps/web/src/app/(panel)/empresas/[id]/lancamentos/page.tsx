import type { Metadata } from "next";
import { Suspense } from "react";
import { api, load, type Schemas } from "@/lib/api/client";
import { formatDate, money, today } from "@/lib/format";
import { ENTRY_ORIGIN } from "@/lib/labels";
import { pageFromQuery, periodFromQuery, queryText } from "@/lib/period";
import { currentUser } from "@/lib/session";
import { Pagination } from "@/components/pagination";
import { PeriodPicker } from "@/components/period-picker";
import { Alert, Badge, EmptyState, LinkButton, Loading } from "@/components/ui";
import { ReverseEntry } from "./reverse-entry";

export const metadata: Metadata = { title: "Lançamentos" };

type Entry = Schemas["JournalEntryView"];

export default function JournalEntries(props: PageProps<"/empresas/[id]/lancamentos">) {
  return (
    <Suspense fallback={<Loading />}>
      <EntryList {...props} />
    </Suspense>
  );
}

async function EntryList({ params, searchParams }: PageProps<"/empresas/[id]/lancamentos">) {
  const [{ id }, query, user, client] = await Promise.all([params, searchParams, currentUser(), api()]);
  const period = periodFromQuery(query);
  const search = queryText(query, "search");
  const [result, accounts] = await Promise.all([
    client
      .GET("/api/companies/{companyId}/journal-entries", {
        params: { path: { companyId: id }, query: { ...period, search: search || undefined, page: pageFromQuery(query) } },
      })
      .then(load),
    client.GET("/api/chart-of-accounts").then(load),
  ]);
  const accountNames = new Map(accounts.map((account) => [account.code, account.name]));
  // Só enxerga estornos desta página. Se o estorno caiu em outra, a API recusa o segundo (CTB-007).
  const reversedIds = new Set(result.items.filter((entry) => entry.origin === "REVERSAL").map((entry) => entry.originId));

  return (
    <div className="space-y-4">
      {queryText(query, "registered") && <Alert tone="positive" title="Lançamento registrado." />}
      <div className="flex flex-wrap items-start justify-between gap-4">
        <PeriodPicker period={period} search={search} />
        {user?.writes("ACCOUNTING") && (
          <LinkButton href={`/empresas/${id}/lancamentos/novo`} className="sm:mt-6">
            Novo lançamento
          </LinkButton>
        )}
      </div>
      {result.items.length === 0 ? (
        <EmptyState>
          Nenhum lançamento {search && `com “${search}” `}de {formatDate(period.from)} a {formatDate(period.to)}.
          {!search && " Os que vêm das notas aparecem alguns segundos depois delas."}
        </EmptyState>
      ) : (
        <>
          <ul className="space-y-3">
            {result.items.map((entry) => (
              <li key={entry.id} className="rounded-card border border-line bg-surface">
                <EntryLines entry={entry} accountNames={accountNames} reversed={reversedIds.has(entry.id)} />
                {user?.writes("ACCOUNTING") && entry.origin === "MANUAL" && !reversedIds.has(entry.id) && <ReverseEntry entryId={entry.id} today={today()} />}
              </li>
            ))}
          </ul>
          <Pagination {...result} query={{ ...query, registered: undefined }} />
        </>
      )}
    </div>
  );
}

function EntryLines({ entry, accountNames, reversed }: { entry: Entry; accountNames: Map<string, string>; reversed: boolean }) {
  const origin = ENTRY_ORIGIN[entry.origin];
  return (
    <>
      <div className="flex flex-wrap items-center gap-3 border-b border-line px-4 py-2.5 text-sm">
        <span className="tabular text-muted">{formatDate(entry.postedOn)}</span>
        <span className="font-medium">{entry.memo}</span>
        <Badge tone={origin.tone}>{origin.label}</Badge>
        {reversed && <Badge tone="danger">Estornado</Badge>}
      </div>
      <table className="w-full text-sm">
        <thead className="sr-only">
          <tr>
            <th>Lado</th>
            <th>Conta</th>
            <th>Valor</th>
          </tr>
        </thead>
        <tbody>
          {entry.lines.map((line, index) => (
            <tr key={index} className="border-t border-line first:border-0">
              <td className="w-20 py-1.5 pl-4 text-muted sm:w-24">{line.side === "D" ? "Débito" : "Crédito"}</td>
              <td className={line.side === "C" ? "py-1.5 pr-2 pl-6 sm:pl-10" : "px-2 py-1.5 sm:px-4"}>
                <span className="mr-2 block font-mono text-xs text-muted sm:inline">{line.account}</span>
                {accountNames.get(line.account)}
              </td>
              <td className="tabular px-4 py-1.5 text-right">{money(line.amount)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  );
}
