import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, ErroApi, dados } from "@/lib/api/client";
import { usuarioAtual } from "@/lib/sessao";
import { Alerta, Carregando, Titulo } from "@/components/ui";
import { FormularioNota } from "./formulario-nota";

export const metadata: Metadata = { title: "Emitir NF-e" };

export default function NovaNota(props: PageProps<"/empresas/[id]/notas/nova">) {
  return (
    <div className="space-y-6">
      <Titulo subtitulo="Informe só o destinatário e os itens. Natureza, CFOP, ICMS, PIS, COFINS e IBS/CBS vêm do perfil de emissão.">Emitir NF-e</Titulo>
      <Suspense fallback={<Carregando linhas={6} />}>
        <Conteudo {...props} />
      </Suspense>
    </div>
  );
}

async function Conteudo({ params }: PageProps<"/empresas/[id]/notas/nova">) {
  const [{ id }, usuario, cliente] = await Promise.all([params, usuarioAtual(), api()]);
  if (!usuario?.podeEscrever) {
    return <Alerta titulo="Seu papel é de auditor: você consulta, mas não emite notas." />;
  }

  const [configuracao, perfis] = await Promise.all([
    cliente
      .GET("/api/companies/{companyId}/invoice-settings", { params: { path: { companyId: id } } })
      .then(dados)
      .catch((e) => {
        if (e instanceof ErroApi && e.codigo === "EMI-010") return null;
        throw e;
      }),
    cliente.GET("/api/invoice-profiles").then(dados),
  ]);

  if (!configuracao) {
    return (
      <Alerta titulo="Esta empresa ainda não tem configuração de emissão.">
        Cadastre inscrição estadual, endereço e série em{" "}
        <Link className="font-medium underline" href={`/empresas/${id}/emissao`}>
          Configuração de emissão
        </Link>
        .
      </Alerta>
    );
  }
  const padraoEscritorio = perfis.find((p) => p.padraoDoEscritorio);
  const perfilEmpresa = perfis.find((p) => p.id === configuracao.perfilPadraoId);
  const aplicado = perfilEmpresa ?? padraoEscritorio;
  if (!aplicado) {
    return (
      <Alerta titulo="Nenhum perfil de emissão aplicável.">
        Crie um perfil em{" "}
        <Link className="font-medium underline" href="/perfis">
          Perfis de emissão
        </Link>{" "}
        e marque como padrão do escritório, ou escolha um para esta empresa.
      </Alerta>
    );
  }

  return (
    <FormularioNota
      empresaId={id}
      perfis={perfis.map((p) => ({ id: p.id!, nome: p.nome }))}
      perfilAplicado={{ nome: aplicado.nome, origem: perfilEmpresa ? "da empresa" : "padrão do escritório" }}
      ambiente={configuracao.ambiente ?? "HOMOLOGACAO"}
      proximoNumero={configuracao.proximoNumero ?? 1}
      serie={configuracao.serie ?? 1}
    />
  );
}
