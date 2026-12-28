import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { getCompany } from "@/lib/company";
import { currentUser } from "@/lib/session";
import { Alert, Loading, SectionTitle } from "@/components/ui";
import { DocumentForm } from "./document-form";

export const metadata: Metadata = { title: "Digitar documento" };

export default function NewDocument(props: PageProps<"/empresas/[id]/documentos/novo">) {
  return (
    <div className="space-y-6">
      <SectionTitle subtitle="Para nota de serviço e para a que você não tem em XML. As NF-e emitidas no Razão já entram sozinhas.">Digitar documento fiscal</SectionTitle>
      <Suspense fallback={<Loading rows={6} />}>
        <Content {...props} />
      </Suspense>
    </div>
  );
}

async function Content({ params }: PageProps<"/empresas/[id]/documentos/novo">) {
  const { id } = await params;
  const [company, user] = await Promise.all([getCompany(id), currentUser()]);
  if (!user?.writes("DOCUMENTS")) {
    return <Alert tone="info" title="Sua função permite consultar, mas não registra documentos." />;
  }
  return (
    <div className="space-y-6">
      <p className="text-sm text-muted">
        Tem o XML?{" "}
        <Link href={`/empresas/${id}/documentos/importar`} className="font-medium text-link underline-offset-4 hover:underline">
          Importar XML
        </Link>{" "}
        evita digitar e já confere a assinatura.
      </p>
      <DocumentForm companyId={id} simplified={company.regime === "SIMPLIFIED"} />
    </div>
  );
}
