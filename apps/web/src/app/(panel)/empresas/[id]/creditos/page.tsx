import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, load } from "@/lib/api/client";
import { currentListView } from "@/lib/current-list-view";
import { currentMonth } from "@/lib/format";
import { monthFromQuery, pageFromQuery } from "@/lib/period";
import { currentUser } from "@/lib/session";
import { Pagination } from "@/components/pagination";
import { Loading, SectionTitle } from "@/components/ui";
import { ViewPicker } from "@/components/view-picker";
import { PendingCredits } from "./pending-credits";

export const metadata: Metadata = { title: "Créditos" };

export default function Credits(props: PageProps<"/empresas/[id]/creditos">) {
  return (
    <div className="space-y-6">
      <SectionTitle
        subtitle={
          <>
            O crédito de CBS e IBS vale quando o fornecedor paga o imposto da nota. Com a credencial da empresa, a{" "}
            <Suspense fallback="conferência com a Receita">
              <AuthorityLink params={props.params} />
            </Suspense>{" "}
            confirma sozinha. Sem ela, confira com o fornecedor e confirme aqui.
          </>
        }
      >
        Créditos por confirmar
      </SectionTitle>
      <Suspense fallback={<Loading />}>
        <Content {...props} />
      </Suspense>
    </div>
  );
}

async function AuthorityLink({ params }: Pick<PageProps<"/empresas/[id]/creditos">, "params">) {
  const { id } = await params;
  return (
    <Link href={`/empresas/${id}/receita`} className="font-medium text-link underline underline-offset-2">
      conferência com a Receita
    </Link>
  );
}

async function Content({ params, searchParams }: PageProps<"/empresas/[id]/creditos">) {
  const [{ id }, query, user, view, client] = await Promise.all([params, searchParams, currentUser(), currentListView(), api()]);
  const result = load(
    await client.GET("/api/companies/{companyId}/pending-credits", { params: { path: { companyId: id }, query: { page: pageFromQuery(query) } } }),
  );
  return (
    <div className="space-y-4">
      {result.items.length > 0 && (
        <div className="flex">
          <ViewPicker view={view} />
        </div>
      )}
      <PendingCredits
        view={view}
        companyId={id}
        documents={result.items}
        period={monthFromQuery(query)}
        maxPeriod={currentMonth()}
        readOnly={!user?.writes("DOCUMENTS")}
      />
      <Pagination {...result} query={query} />
    </div>
  );
}
