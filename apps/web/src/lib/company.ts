import "server-only";
import { cache } from "react";
import { api, load, loadOrNull } from "@/lib/api/client";

/** A empresa da URL. Uma busca só por página, mesmo que o layout e a página precisem dela. */
export const getCompany = cache(async (id: string) => load(await (await api()).GET("/api/companies/{id}", { params: { path: { id } } })));

/** Endereço assinado do logo, válido por 10 minutos, ou null se a empresa não tem logo. */
export async function getLogoUrl(companyId: string) {
  const client = await api();
  const logo = loadOrNull(await client.GET("/api/companies/{companyId}/logo", { params: { path: { companyId } } }), "EMP-004");
  return logo?.url ?? null;
}
