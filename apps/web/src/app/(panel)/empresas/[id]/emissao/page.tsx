import type { Metadata } from "next";
import { Suspense } from "react";
import { api, load, loadOrNull } from "@/lib/api/client";
import { getCompany, getLogoUrl } from "@/lib/company";
import { currentUser } from "@/lib/session";
import { Loading, SectionTitle } from "@/components/ui";
import { CompanyCertificate } from "./company-certificate";
import { CompanyLogo } from "./company-logo";
import { SefazStatus } from "./sefaz-status";
import { ServiceSettingsForm } from "./service-settings-form";
import { SettingsForm } from "./settings-form";

export const metadata: Metadata = { title: "Emissão" };

export default function Issuing(props: PageProps<"/empresas/[id]/emissao">) {
  return (
    <div className="space-y-6">
      <p className="max-w-[75ch] text-sm text-muted">
        O que é da empresa e não muda de nota para nota. Os impostos da mercadoria ficam no perfil de emissão e os do serviço, no cadastro de serviços: os dois valem para
        várias empresas.
      </p>
      <Suspense fallback={<Loading rows={6} />}>
        <Content {...props} />
      </Suspense>
    </div>
  );
}

async function Content({ params }: PageProps<"/empresas/[id]/emissao">) {
  const [{ id }, user, client] = await Promise.all([params, currentUser(), api()]);
  const path = { params: { path: { companyId: id } } };
  const invoicing = user?.reads("INVOICING") ?? false;
  const [company, settings, serviceSettings, certificate, profiles, logoUrl] = await Promise.all([
    getCompany(id),
    invoicing ? client.GET("/api/companies/{companyId}/invoice-settings", path).then((result) => loadOrNull(result, "EMI-010")) : null,
    invoicing ? client.GET("/api/companies/{companyId}/service-settings", path).then((result) => loadOrNull(result, "NFS-003")) : null,
    client.GET("/api/companies/{companyId}/certificate", path).then((result) => loadOrNull(result, "EMI-022")),
    invoicing ? client.GET("/api/invoice-profiles").then(load) : [],
    getLogoUrl(id),
  ]);
  const readOnly = !user?.writes("INVOICING");
  return (
    <div className="space-y-12">
      <CompanyCertificate companyId={id} certificate={certificate} readOnly={!user?.writes("CREDENTIALS")} />
      <CompanyLogo companyId={id} url={logoUrl} readOnly={!user?.writes("COMPANIES")} />
      {invoicing && (
        <>
          <section id="nfe" className="space-y-6">
            <SectionTitle subtitle="Venda de mercadoria, autorizada pela SEFAZ do estado.">NF-e</SectionTitle>
            {settings && (
              <Suspense fallback={<Loading rows={1} />}>
                <SefazStatus companyId={id} />
              </Suspense>
            )}
            <SettingsForm
              companyId={id}
              current={settings}
              profiles={profiles.map(({ id: profileId, name, officeDefault }) => ({ id: profileId, name, officeDefault: officeDefault ?? false }))}
              simplified={company.regime === "SIMPLIFIED"}
              readOnly={readOnly}
            />
            </section>
          <section id="nfse" className="scroll-mt-6 space-y-6">
            <SectionTitle subtitle="Serviço prestado, pelo emissor nacional. Vale para município que aderiu a ele; nome e endereço da empresa saem do CNPJ.">NFS-e</SectionTitle>
            <ServiceSettingsForm companyId={id} current={serviceSettings} simplified={company.regime === "SIMPLIFIED"} readOnly={readOnly} />
          </section>
        </>
      )}
    </div>
  );
}
