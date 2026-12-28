import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, load } from "@/lib/api/client";
import { getCompany } from "@/lib/company";
import { currentMonth } from "@/lib/format";
import { queryText } from "@/lib/period";
import { currentUser } from "@/lib/session";
import { Alert, Loading, SectionTitle } from "@/components/ui";
import { MonthRates } from "./month-rates";

export const metadata: Metadata = { title: "Alíquotas do Simples" };

export default function SimplifiedRates(props: PageProps<"/empresas/[id]/simples">) {
  return (
    <div className="space-y-6">
      <SectionTitle subtitle="A alíquota efetiva muda todo mês com a receita dos últimos 12. Copie do PGDAS-D a de cada atividade e as partes da CBS e do IBS dentro dela. Vale para a matriz e as filiais.">
        Alíquotas efetivas do Simples
      </SectionTitle>
      <Suspense fallback={<Loading rows={6} />}>
        <Content {...props} />
      </Suspense>
    </div>
  );
}

async function Content({ params, searchParams }: PageProps<"/empresas/[id]/simples">) {
  const [{ id }, query, user, client] = await Promise.all([params, searchParams, currentUser(), api()]);
  const company = await getCompany(id);
  if (company.regime !== "SIMPLIFIED") {
    return <Alert tone="info" title="Esta empresa é do regime regular e não usa alíquota efetiva." />;
  }
  const requested = queryText(query, "year");
  const year = /^20\d{2}$/.test(requested) ? Number(requested) : Number(currentMonth().slice(0, 4));
  const months = load(await client.GET("/api/companies/{companyId}/simplified-rates", { params: { path: { companyId: id }, query: { year } } }));
  const rates = new Map(months.map((month) => [month.period, month.rates]));
  const periods = Array.from({ length: 12 }, (_, i) => `${year}-${String(i + 1).padStart(2, "0")}`);

  return (
    <div className="space-y-4">
      <nav aria-label="Ano" className="flex items-center gap-4 text-sm">
        <Link href={`?year=${year - 1}`} className="text-link underline-offset-4 hover:underline">
          {year - 1}
        </Link>
        <strong className="text-base font-semibold">{year}</strong>
        <Link href={`?year=${year + 1}`} className="text-link underline-offset-4 hover:underline">
          {year + 1}
        </Link>
      </nav>
      <ul className="divide-y divide-line rounded-card border border-line bg-surface">
        {periods.map((period, index) => (
          <MonthRates
            key={period}
            companyId={id}
            period={period}
            rates={rates.get(period) ?? []}
            // O mês novo costuma repetir as atividades do anterior: já vêm preenchidas, só as alíquotas mudam.
            suggestedActivities={(rates.get(periods[index - 1] ?? "") ?? []).map((rate) => rate.activityCode)}
            readOnly={!user?.writes("TAXES")}
          />
        ))}
      </ul>
    </div>
  );
}
