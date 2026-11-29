import type { Metadata } from "next";
import { Suspense } from "react";
import { api, ErroApi, dados } from "@/lib/api/client";
import { usuarioAtual } from "@/lib/sessao";
import { Carregando } from "@/components/ui";
import { FormularioConfiguracao } from "./formulario-configuracao";

export const metadata: Metadata = { title: "Configuração de emissão" };

export default function ConfiguracaoEmissao(props: PageProps<"/empresas/[id]/emissao">) {
  return (
    <div className="space-y-4">
      <p className="max-w-2xl text-sm text-stone-600">
        O que é da empresa e não muda de nota para nota. As regras tributárias (CFOP, ICMS, PIS, COFINS, IBS/CBS) ficam no perfil de emissão, que vale para várias empresas.
      </p>
      <Suspense fallback={<Carregando linhas={6} />}>
        <Conteudo {...props} />
      </Suspense>
    </div>
  );
}

async function Conteudo({ params }: PageProps<"/empresas/[id]/emissao">) {
  const [{ id }, usuario, cliente] = await Promise.all([params, usuarioAtual(), api()]);
  const [atual, perfis] = await Promise.all([
    cliente
      .GET("/api/companies/{companyId}/invoice-settings", { params: { path: { companyId: id } } })
      .then(dados)
      .catch((e) => {
        if (e instanceof ErroApi && e.codigo === "EMI-010") return null;
        throw e;
      }),
    cliente.GET("/api/invoice-profiles").then(dados),
  ]);
  return (
    <FormularioConfiguracao
      empresaId={id}
      atual={atual}
      perfis={perfis.map((p) => ({ id: p.id!, nome: p.nome, padrao: !!p.padraoDoEscritorio }))}
      somenteLeitura={!usuario?.podeEscrever}
    />
  );
}
