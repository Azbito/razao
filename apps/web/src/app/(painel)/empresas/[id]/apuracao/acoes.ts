"use server";

import { refresh } from "next/cache";
import { api, dados } from "@/lib/api/client";
import { falha, type EstadoAcao } from "@/lib/acao";

export async function fecharCompetencia(empresaId: string, periodo: string, _: EstadoAcao): Promise<EstadoAcao> {
  try {
    const cliente = await api();
    dados(await cliente.POST("/api/companies/{companyId}/tax-periods/{period}/close", { params: { path: { companyId: empresaId, period: periodo } } }));
  } catch (e) {
    return falha(e);
  }
  refresh();
  return { ok: true, mensagem: "Competência fechada. O lançamento de compensação já foi gerado." };
}
