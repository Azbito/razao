import { api } from "@/lib/api/client";

/** O navegador não fala com a API: o download do XML autorizado passa por aqui com o token do usuário. */
export async function GET(_: Request, { params }: RouteContext<"/notas/[id]/xml">) {
  const { id } = await params;
  const cliente = await api();
  const { data, response } = await cliente.GET("/api/invoices/{id}/xml", { params: { path: { id } }, parseAs: "text" });
  if (!response.ok || data === undefined) {
    return new Response("Nota não encontrada.", { status: response.status === 401 ? 401 : 404 });
  }
  return new Response(data, {
    headers: {
      "Content-Type": "application/xml; charset=utf-8",
      "Content-Disposition": response.headers.get("Content-Disposition") ?? `attachment; filename="${id}.xml"`,
    },
  });
}
