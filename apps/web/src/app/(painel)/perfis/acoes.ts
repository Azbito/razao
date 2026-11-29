"use server";

import { redirect } from "next/navigation";
import { refresh } from "next/cache";
import { api, dados, type Esquemas } from "@/lib/api/client";
import { falha, type EstadoAcao } from "@/lib/acao";

function perfil(form: FormData): Esquemas["DadosPerfil"] {
  const texto = (nome: string) => {
    const v = form.get(nome);
    return typeof v === "string" && v.trim() !== "" ? v.trim() : undefined;
  };
  const numero = (nome: string) => (texto(nome) === undefined ? undefined : Number(texto(nome)!.replace(",", ".")));
  return {
    nome: texto("nome") ?? "",
    padraoDoEscritorio: form.get("padraoDoEscritorio") === "on",
    naturezaOperacao: texto("naturezaOperacao") ?? "",
    cfopInterno: texto("cfopInterno") ?? "",
    cfopInterestadual: texto("cfopInterestadual") ?? "",
    finalidade: numero("finalidade") ?? 1,
    origemMercadoria: numero("origemMercadoria") ?? 0,
    consumidorFinal: form.get("consumidorFinal") === "on",
    presenca: (texto("presenca") ?? "9") as Esquemas["DadosPerfil"]["presenca"],
    modalidadeFrete: (texto("modalidadeFrete") ?? "9") as Esquemas["DadosPerfil"]["modalidadeFrete"],
    formaPagamento: texto("formaPagamento") ?? "15",
    unidadePadrao: texto("unidadePadrao") ?? "UN",
    icms: {
      cst: (texto("icmsCst") ?? "00") as Esquemas["DadosPerfil"]["icms"]["cst"],
      aliquotaInterna: numero("icmsAliquotaInterna"),
      aliquotaInterestadual: numero("icmsAliquotaInterestadual"),
    },
    pis: { cst: (texto("pisCst") ?? "01") as Esquemas["Contribuicao"]["cst"], aliquota: numero("pisAliquota") },
    cofins: { cst: (texto("cofinsCst") ?? "01") as Esquemas["Contribuicao"]["cst"], aliquota: numero("cofinsAliquota") },
    ibsCbs: { cst: texto("ibsCbsCst") ?? "000", cClassTrib: texto("cClassTrib") ?? "000001" },
    informacoesComplementares: texto("informacoesComplementares"),
  };
}

export async function salvarPerfil(id: string | null, _: EstadoAcao, form: FormData): Promise<EstadoAcao> {
  try {
    const cliente = await api();
    if (id) {
      dados(await cliente.PUT("/api/invoice-profiles/{id}", { params: { path: { id } }, body: perfil(form) }));
    } else {
      dados(await cliente.POST("/api/invoice-profiles", { body: perfil(form) }));
    }
  } catch (e) {
    return falha(e);
  }
  redirect("/perfis");
}

export async function removerPerfil(id: string, _: EstadoAcao): Promise<EstadoAcao> {
  try {
    const cliente = await api();
    const { response, error } = await cliente.DELETE("/api/invoice-profiles/{id}", { params: { path: { id } } });
    if (!response.ok) dados({ error: error ?? {}, response });
  } catch (e) {
    return falha(e);
  }
  refresh();
  return { ok: true };
}
