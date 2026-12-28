import type { NextRequest } from "next/server";
import { api, unwrap } from "@/lib/api/client";

/** Nome oficial de um NCM (8 dígitos) ou NBS (9 dígitos). */
export async function GET(request: NextRequest) {
  const code = request.nextUrl.searchParams.get("code") ?? "";
  const client = await api();
  const answer =
    code.length === 8
      ? await client.GET("/api/reference/commodities/{code}", { params: { path: { code } } })
      : await client.GET("/api/reference/services/{code}", { params: { path: { code } } });
  return Response.json(unwrap(answer));
}
