import { api } from "@/lib/api/client";
import { download, XML } from "@/lib/api/download";

export async function GET(_: Request, { params }: RouteContext<"/nfse/[id]/xml">) {
  const { id } = await params;
  const client = await api();
  return download(await client.GET("/api/service-invoices/{id}/xml", { params: { path: { id } }, parseAs: "text" }), XML, `${id}.xml`);
}
