import type { Metadata } from "next";
import { Suspense } from "react";
import { api, load } from "@/lib/api/client";
import { queryText } from "@/lib/period";
import { currentUser } from "@/lib/session";
import { BackLink, Loading, PageTitle } from "@/components/ui";
import { ServiceForm } from "../service-form";
import { ServicePicker } from "../service-picker";

export const metadata: Metadata = { title: "Serviço" };

export default function EditService(props: PageProps<"/servicos/[id]">) {
  return (
    <div className="space-y-6">
      <BackLink href="/servicos">Serviços</BackLink>
      <Suspense fallback={<Loading rows={6} />}>
        <Content {...props} />
      </Suspense>
    </div>
  );
}

async function Content({ params, searchParams }: PageProps<"/servicos/[id]">) {
  const [{ id }, query, user, client] = await Promise.all([params, searchParams, currentUser(), api()]);
  const service = load(await client.GET("/api/service-profiles/{id}", { params: { path: { id } } }));
  const search = queryText(query, "search");
  const code = queryText(query, "code") || service.serviceListCode;
  const changing = user?.writes("INVOICING") && (search !== "" || queryText(query, "change") !== "");
  return (
    <>
      <PageTitle subtitle="A mudança vale para as próximas notas. As já emitidas não mudam.">{service.name}</PageTitle>
      {changing ? (
        <ServicePicker path={`/servicos/${id}`} search={search} />
      ) : (
        <ServiceForm
          id={id}
          listed={load(await client.GET("/api/service-catalog/{code}", { params: { path: { code } } }))}
          current={service}
          readOnly={!user?.writes("INVOICING")}
        />
      )}
    </>
  );
}
