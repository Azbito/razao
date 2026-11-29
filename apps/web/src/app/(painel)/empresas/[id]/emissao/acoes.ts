"use server";

import { refresh } from "next/cache";
import { api, dados } from "@/lib/api/client";
import { falha, type EstadoAcao } from "@/lib/acao";

export async function salvarConfiguracao(empresaId: string, _: EstadoAcao, form: FormData): Promise<EstadoAcao> {
  const texto = (nome: string) => {
    const v = form.get(nome);
    return typeof v === "string" && v.trim() !== "" ? v.trim() : undefined;
  };
  try {
    const cliente = await api();
    dados(
      await cliente.PUT("/api/companies/{companyId}/invoice-settings", {
        params: { path: { companyId: empresaId } },
        body: {
          perfilPadraoId: texto("perfilPadraoId") ?? null,
          inscricaoEstadual: texto("inscricaoEstadual") ?? "",
          serie: Number(texto("serie") ?? 1),
          proximoNumero: texto("proximoNumero") ? Number(texto("proximoNumero")) : undefined,
          ambiente: (texto("ambiente") ?? "HOMOLOGACAO") as "HOMOLOGACAO" | "PRODUCAO",
          endereco: {
            logradouro: texto("logradouro") ?? "",
            numero: texto("numero") ?? "",
            complemento: texto("complemento") ?? null,
            bairro: texto("bairro") ?? "",
            municipio: texto("municipio") ?? "",
            cep: (texto("cep") ?? "").replace(/\D/g, ""),
          },
        },
      }),
    );
  } catch (e) {
    return falha(e);
  }
  refresh();
  return { ok: true, mensagem: "Configuração salva. A empresa já pode emitir NF-e." };
}
