import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, load, loadOrNull } from "@/lib/api/client";
import { getCompany } from "@/lib/company";
import { today } from "@/lib/format";
import { currentUser } from "@/lib/session";
import { Alert, Loading, SectionTitle } from "@/components/ui";
import { ServiceInvoiceForm } from "./service-invoice-form";

export const metadata: Metadata = { title: "Emitir NFS-e" };

export default function NewServiceInvoicePage(props: PageProps<"/empresas/[id]/notas/servicos/nova">) {
  return (
    <div className="space-y-6">
      <SectionTitle subtitle="Informe o serviço, o valor e o cliente. Os códigos e a alíquota do ISS vêm do cadastro do serviço.">Emitir NFS-e</SectionTitle>
      <Suspense fallback={<Loading rows={6} />}>
        <Content {...props} />
      </Suspense>
    </div>
  );
}

async function Content({ params }: PageProps<"/empresas/[id]/notas/servicos/nova">) {
  const [{ id }, user, client] = await Promise.all([params, currentUser(), api()]);
  if (!user?.writes("INVOICING")) return <Alert tone="info" title="Sua função permite consultar, mas não emite notas." />;

  const [company, settings, services] = await Promise.all([
    getCompany(id),
    client.GET("/api/companies/{companyId}/service-settings", { params: { path: { companyId: id } } }).then((result) => loadOrNull(result, "NFS-003")),
    client.GET("/api/service-profiles").then(load),
  ]);
  if (!settings) {
    return (
      <Alert tone="warning" title="Faltam os dados de NFS-e desta empresa.">
        Preencha série e ambiente em{" "}
        <Link className="font-medium underline underline-offset-2" href={`/empresas/${id}/emissao#nfse`}>
          Emissão
        </Link>
        .
      </Alert>
    );
  }
  if (services.length === 0) {
    return (
      <Alert tone="warning" title="Falta cadastrar o serviço prestado.">
        Cadastre em{" "}
        <Link className="font-medium underline underline-offset-2" href="/servicos/novo">
          Serviços
        </Link>{" "}
        e volte aqui para emitir.
      </Alert>
    );
  }
  return (
    <ServiceInvoiceForm
      companyId={id}
      services={services}
      production={settings.environment === "PRODUCTION"}
      number={settings.nextNumber ?? 1}
      series={settings.series ?? 1}
      microEntrepreneur={company.regime === "SIMPLIFIED" && settings.microEntrepreneur === true}
      today={today()}
    />
  );
}
