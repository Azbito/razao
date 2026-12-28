import { api } from "@/lib/api/client";
import { download, PDF } from "@/lib/api/download";

export async function GET(_: Request, { params }: RouteContext<"/nfse/[id]/danfse">) {
  const { id } = await params;
  const client = await api();
  return download(await client.GET("/api/service-invoices/{id}/danfse", { params: { path: { id } }, parseAs: "arrayBuffer" }), PDF, `${id}.pdf`);
}
