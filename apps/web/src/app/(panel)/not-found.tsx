import { LinkButton, PageTitle } from "@/components/ui";

export default function RecordNotFound() {
  return (
    <div className="space-y-4">
      <PageTitle subtitle="Ele não existe ou é de outro escritório.">Registro não encontrado</PageTitle>
      <LinkButton href="/empresas" variant="secondary">
        Ver empresas
      </LinkButton>
    </div>
  );
}
