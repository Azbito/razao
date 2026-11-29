"use server";

import { redirect } from "next/navigation";
import { api, dados } from "@/lib/api/client";
import { falha, type EstadoAcao } from "@/lib/acao";

export async function cadastrarEmpresa(_: EstadoAcao, form: FormData): Promise<EstadoAcao> {
  const cliente = await api();
  let id: string;
  try {
    const empresa = dados(
      await cliente.POST("/api/companies", {
        body: {
          cnpj: String(form.get("cnpj")),
          razaoSocial: String(form.get("razaoSocial")),
          uf: String(form.get("uf")),
          municipioIbge: Number(form.get("municipioIbge")),
          regime: String(form.get("regime")) as "REGULAR" | "SIMPLES_NACIONAL",
        },
      }),
    );
    id = empresa.id!;
  } catch (e) {
    return falha(e);
  }
  redirect(`/empresas/${id}/emissao`);
}
