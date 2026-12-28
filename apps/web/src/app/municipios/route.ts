import type { NextRequest } from "next/server";
import { api, unwrap } from "@/lib/api/client";
import { cityLabel } from "@/lib/cities";

/** Sugestões do campo de município enquanto a pessoa escreve. */
export async function GET(request: NextRequest) {
  const search = request.nextUrl.searchParams.get("search") ?? "";
  const client = await api();
  return Response.json(unwrap(await client.GET("/api/cities", { params: { query: { search } } })).map(cityLabel));
}
