import type { Metadata } from "next";
import { Suspense } from "react";
import { getCompany } from "@/lib/company";
import { formatTaxId } from "@/lib/format";
import { currentUser } from "@/lib/session";
import { Alert, Loading, SectionTitle } from "@/components/ui";
import { ImportForm } from "./import-form";

export const metadata: Metadata = { title: "Importar XML" };

export default function ImportDocuments(props: PageProps<"/empresas/[id]/documentos/importar">) {
  return (
    <div className="space-y-6">
      <SectionTitle subtitle="Notas de compra e de venda autorizadas pela SEFAZ, e os cancelamentos delas. Mandar o mesmo arquivo de novo não repete a nota.">
        Importar XML
      </SectionTitle>
      <Suspense fallback={<Loading rows={3} />}>
        <Content {...props} />
      </Suspense>
    </div>
  );
}

async function Content({ params }: PageProps<"/empresas/[id]/documentos/importar">) {
  const { id } = await params;
  const [company, user] = await Promise.all([getCompany(id), currentUser()]);
  if (!user?.writes("DOCUMENTS")) {
    return <Alert tone="info" title="Sua função permite consultar, mas não importa notas." />;
  }
  return <ImportForm companyId={id} taxId={formatTaxId(company.taxId)} />;
}
