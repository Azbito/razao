"use server";

import { redirect } from "next/navigation";
import { api, dados, type Esquemas } from "@/lib/api/client";
import { falha, type EstadoAcao } from "@/lib/acao";

type Previa = Esquemas["PreviaNota"];

/** FormData do formulário → corpo do POST. Itens vêm como itens.0.codigo, itens.0.ncm… */
function pedido(form: FormData): Esquemas["NovaNotaFiscal"] {
  const texto = (nome: string) => {
    const v = form.get(nome);
    return typeof v === "string" && v.trim() !== "" ? v.trim() : undefined;
  };
  const indices = new Set<number>();
  for (const chave of form.keys()) {
    const m = /^itens\.(\d+)\./.exec(chave);
    if (m) indices.add(Number(m[1]));
  }
  return {
    perfilId: texto("perfilId"),
    destinatario: {
      documento: texto("documento") ?? "",
      nome: texto("nome") ?? "",
      inscricaoEstadual: texto("inscricaoEstadual"),
      email: texto("email"),
      endereco: {
        logradouro: texto("logradouro") ?? "",
        numero: texto("numeroEndereco") ?? "",
        complemento: texto("complemento"),
        bairro: texto("bairro") ?? "",
        municipioIbge: Number(texto("municipioIbge")),
        municipio: texto("municipio") ?? "",
        uf: texto("uf") ?? "",
        cep: (texto("cep") ?? "").replace(/\D/g, ""),
      },
    },
    itens: [...indices].sort((a, b) => a - b).map((i) => ({
      codigo: texto(`itens.${i}.codigo`) ?? "",
      descricao: texto(`itens.${i}.descricao`) ?? "",
      ncm: (texto(`itens.${i}.ncm`) ?? "").replace(/\D/g, ""),
      quantidade: Number(texto(`itens.${i}.quantidade`)?.replace(",", ".")),
      valorUnitario: Number(texto(`itens.${i}.valorUnitario`)?.replace(",", ".")),
      cfop: texto(`itens.${i}.cfop`),
    })),
    informacoesComplementares: texto("informacoesComplementares"),
  };
}

export async function previa(empresaId: string, _: EstadoAcao<Previa>, form: FormData): Promise<EstadoAcao<Previa>> {
  try {
    const cliente = await api();
    const resultado = dados(
      await cliente.POST("/api/companies/{companyId}/invoices/preview", { params: { path: { companyId: empresaId } }, body: pedido(form) }),
    );
    return { ok: true, dados: resultado };
  } catch (e) {
    return falha(e);
  }
}

export async function emitir(empresaId: string, _: EstadoAcao, form: FormData): Promise<EstadoAcao> {
  let destino: string;
  try {
    const cliente = await api();
    const nota = dados(
      await cliente.POST("/api/companies/{companyId}/invoices", { params: { path: { companyId: empresaId } }, body: pedido(form) }),
    );
    destino = `/empresas/${empresaId}/notas?period=${nota.competencia}&emitida=${nota.numero}`;
  } catch (e) {
    return falha(e);
  }
  redirect(destino);
}
