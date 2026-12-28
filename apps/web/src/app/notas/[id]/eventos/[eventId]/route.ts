import { api } from "@/lib/api/client";
import { download, XML } from "@/lib/api/download";

export async function GET(_: Request, { params }: RouteContext<"/notas/[id]/eventos/[eventId]">) {
  const { id, eventId } = await params;
  const client = await api();
  return download(await client.GET("/api/invoices/{id}/events/{eventId}/xml", { params: { path: { id, eventId } }, parseAs: "text" }), XML, `${eventId}.xml`);
}
