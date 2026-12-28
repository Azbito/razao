import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, load, loadOrNull } from "@/lib/api/client";
import { getCompany } from "@/lib/company";
import { currentUser } from "@/lib/session";
import { Alert, Loading, SectionTitle } from "@/components/ui";
import { InvoiceForm } from "./invoice-form";

export const metadata: Metadata = { title: "Emitir NF-e" };

export default function NewInvoicePage(props: PageProps<"/empresas/[id]/notas/nova">) {
  return (
    <div className="space-y-6">
      <SectionTitle subtitle="Informe o cliente e os itens. Natureza, CFOP, ICMS, PIS, COFINS, CBS e IBS vêm do perfil de emissão.">Emitir NF-e</SectionTitle>
      <Suspense fallback={<Loading rows={6} />}>
        <Content {...props} />
      </Suspense>
    </div>
  );
}

async function Content({ params }: PageProps<"/empresas/[id]/notas/nova">) {
  const [{ id }, user, client] = await Promise.all([params, currentUser(), api()]);
  if (!user?.writes("INVOICING")) {
    return <Alert tone="info" title="Sua função permite consultar, mas não emite notas." />;
  }

  const path = { params: { path: { companyId: id } } };
  const [company, settings, certificate, profiles] = await Promise.all([
    getCompany(id),
    client.GET("/api/companies/{companyId}/invoice-settings", path).then((result) => loadOrNull(result, "EMI-010")),
    client.GET("/api/companies/{companyId}/certificate", path).then((result) => loadOrNull(result, "EMI-022")),
    client.GET("/api/invoice-profiles").then(load),
  ]);

  if (!settings) {
    return (
      <Alert tone="warning" title="Faltam os dados de emissão desta empresa.">
        Preencha inscrição estadual, endereço e série em{" "}
        <Link className="font-medium underline underline-offset-2" href={`/empresas/${id}/emissao`}>
          Emissão
        </Link>
        .
      </Alert>
    );
  }
  const companyProfile = profiles.find((profile) => profile.id === settings.defaultProfileId);
  const profile = companyProfile ?? profiles.find((candidate) => candidate.officeDefault);
  if (!profile) {
    return (
      <Alert tone="warning" title="Falta um perfil de emissão.">
        Crie um em{" "}
        <Link className="font-medium underline underline-offset-2" href="/perfis">
          Perfis de emissão
        </Link>{" "}
        e marque como padrão do escritório, ou escolha um para esta empresa em Emissão.
      </Alert>
    );
  }

  return (
    <div className="space-y-6">
      {certificate?.expired && (
        <Alert tone="warning" title="O certificado digital desta empresa venceu.">
          A SEFAZ vai recusar a nota.{" "}
          <Link className="font-medium underline underline-offset-2" href={`/empresas/${id}/emissao`}>
            Trocar certificado
          </Link>
        </Alert>
      )}
      <InvoiceForm
        companyId={id}
        simplified={company.regime === "SIMPLIFIED"}
        profiles={profiles}
        appliedProfile={profile}
        profileOrigin={companyProfile ? "da empresa" : "padrão do escritório"}
        production={settings.environment === "PRODUCTION"}
        nextNumber={settings.nextNumber ?? 1}
        series={settings.series ?? 1}
      />
    </div>
  );
}
