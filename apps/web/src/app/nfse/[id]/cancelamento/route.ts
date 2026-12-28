import { api } from "@/lib/api/client";
import { download, XML } from "@/lib/api/download";

export async function GET(_: Request, { params }: RouteContext<"/nfse/[id]/cancelamento">) {
  const { id } = await params;
  const client = await api();
  return download(await client.GET("/api/service-invoices/{id}/cancellation/xml", { params: { path: { id } }, parseAs: "text" }), XML, `${id}-cancelamento.xml`);
}
