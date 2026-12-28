import type { Metadata } from "next";
import { Suspense } from "react";
import { api, load } from "@/lib/api/client";
import { today } from "@/lib/format";
import { currentUser } from "@/lib/session";
import { Alert, Loading, SectionTitle } from "@/components/ui";
import { EntryForm } from "./entry-form";

export const metadata: Metadata = { title: "Novo lançamento" };

export default function NewEntry(props: PageProps<"/empresas/[id]/lancamentos/novo">) {
  return (
    <div className="space-y-6">
      <SectionTitle subtitle="Depois de registrado, o lançamento não pode ser editado nem apagado. Para corrigir, estorne.">Novo lançamento</SectionTitle>
      <Suspense fallback={<Loading rows={6} />}>
        <Content {...props} />
      </Suspense>
    </div>
  );
}

async function Content({ params }: PageProps<"/empresas/[id]/lancamentos/novo">) {
  const [{ id }, user, client] = await Promise.all([params, currentUser(), api()]);
  if (!user?.writes("ACCOUNTING")) {
    return <Alert tone="info" title="Sua função permite consultar, mas não faz lançamentos." />;
  }
  const accounts = load(await client.GET("/api/chart-of-accounts"));
  return <EntryForm companyId={id} today={today()} accounts={accounts.filter((account) => account.postable)} />;
}
