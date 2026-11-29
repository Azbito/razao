import { redirect } from "next/navigation";

export default async function Empresa({ params }: PageProps<"/empresas/[id]">) {
  const { id } = await params;
  redirect(`/empresas/${id}/notas`);
}
