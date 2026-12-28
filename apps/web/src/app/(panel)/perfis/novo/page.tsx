import type { Metadata } from "next";
import { Suspense } from "react";
import { currentUser } from "@/lib/session";
import { Alert, BackLink, Loading, PageTitle } from "@/components/ui";
import { ProfileForm } from "../profile-form";

export const metadata: Metadata = { title: "Novo perfil de emissão" };

export default function NewProfile() {
  return (
    <div className="space-y-6">
      <BackLink href="/perfis">Perfis de emissão</BackLink>
      <PageTitle subtitle="Os campos já vêm com o mais comum para venda de mercadoria no regime regular.">Novo perfil de emissão</PageTitle>
      <Suspense fallback={<Loading rows={6} />}>
        <Content />
      </Suspense>
    </div>
  );
}

async function Content() {
  const user = await currentUser();
  if (!user?.writes("INVOICING")) return <Alert tone="info" title="Sua função permite consultar, mas não cria perfis." />;
  return <ProfileForm id={null} readOnly={false} />;
}
