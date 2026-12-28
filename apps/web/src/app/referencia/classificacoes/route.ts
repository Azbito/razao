import { api, unwrap } from "@/lib/api/client";

/** cClassTrib vigentes, da calculadora da Receita. */
export async function GET() {
  const client = await api();
  return Response.json(unwrap(await client.GET("/api/reference/tax-classifications")));
}
