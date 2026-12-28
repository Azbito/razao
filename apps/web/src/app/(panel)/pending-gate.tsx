import { EmptyState, PageTitle } from "@/components/ui";
import { currentUser } from "@/lib/session";

/** Quem ainda não foi liberado não chega às telas: elas pediriam dados que a API recusa. */
export async function PendingGate({ children }: { children: React.ReactNode }) {
  const user = await currentUser();
  if (!user?.pending) return children;
  return (
    <div className="space-y-6">
      <PageTitle>Seu acesso ainda não foi liberado</PageTitle>
      <EmptyState>Peça ao administrador do escritório. Seu nome já aparece na tela Equipe dele; depois de liberado, recarregue esta página.</EmptyState>
    </div>
  );
}
