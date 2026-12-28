import type { Metadata } from "next";
import { Suspense } from "react";
import { api, load } from "@/lib/api/client";
import { queryText } from "@/lib/period";
import { currentUser } from "@/lib/session";
import { Alert, BackLink, Loading, PageTitle } from "@/components/ui";
import { ServiceForm } from "../service-form";
import { ServicePicker } from "../service-picker";

export const metadata: Metadata = { title: "Novo serviço" };

export default function NewService(props: PageProps<"/servicos/novo">) {
  return (
    <div className="space-y-6">
      <BackLink href="/servicos">Serviços</BackLink>
      <PageTitle subtitle="Primeiro ache o serviço na lista nacional do ISS. Os outros códigos vêm sugeridos a partir dele.">Novo serviço</PageTitle>
      <Suspense fallback={<Loading rows={6} />}>
        <Content {...props} />
      </Suspense>
    </div>
  );
}

async function Content({ searchParams }: PageProps<"/servicos/novo">) {
  const [query, user, client] = await Promise.all([searchParams, currentUser(), api()]);
  if (!user?.writes("INVOICING")) return <Alert tone="info" title="Sua função permite consultar, mas não cadastra serviços." />;
  const code = queryText(query, "code");
  if (!code) return <ServicePicker path="/servicos/novo" search={queryText(query, "search")} />;
  const listed = load(await client.GET("/api/service-catalog/{code}", { params: { path: { code } } }));
  return <ServiceForm id={null} listed={listed} readOnly={false} />;
}
