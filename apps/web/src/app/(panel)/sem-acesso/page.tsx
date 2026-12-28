import type { Metadata } from "next";
import { EmptyState, LinkButton, PageTitle } from "@/components/ui";

export const metadata: Metadata = { title: "Sem acesso" };

export default function NoAccess() {
  return (
    <div className="space-y-6">
      <PageTitle>Sem acesso</PageTitle>
      <EmptyState action={<LinkButton href="/empresas">Ir para as empresas</LinkButton>}>
        Sua função não inclui esta parte do Razão. Se você precisa dela, peça ao administrador do escritório.
      </EmptyState>
    </div>
  );
}
