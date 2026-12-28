import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, dados } from "@/lib/api/client";
import { usuarioAtual } from "@/lib/sessao";
import { percentual } from "@/lib/formatos";
import { Carregando, LinkBotao, Selo, Tabela, Titulo, Vazio } from "@/components/ui";
import { RemoverPerfil } from "./remover-perfil";

export const metadata: Metadata = { title: "Perfis de emissão" };

export default function Perfis() {
  return (
    <div className="space-y-6">
      <Titulo
        subtitulo="Configure uma vez e use em várias empresas. Na emissão, o contador só informa destinatário e itens."
        acoes={<LinkBotao href="/perfis/novo">Novo perfil</LinkBotao>}
      >
        Perfis de emissão
      </Titulo>
      <Suspense fallback={<Carregando />}>
        <ListaPerfis />
      </Suspense>
    </div>
  );
}

async function ListaPerfis() {
  const [usuario, cliente] = await Promise.all([usuarioAtual(), api()]);
  const perfis = dados(await cliente.GET("/api/invoice-profiles"));
  if (perfis.length === 0) {
    return <Vazio>Nenhum perfil ainda. Crie o primeiro e marque como padrão do escritório.</Vazio>;
  }
  return (
    <Tabela>
      <thead>
        <tr>
          <th>Perfil</th>
          <th>CFOP</th>
          <th>ICMS</th>
          <th>PIS / COFINS</th>
          <th>IBS/CBS</th>
          <th />
        </tr>
      </thead>
      <tbody>
        {perfis.map((p) => (
          <tr key={p.id}>
            <td>
              <div className="flex items-center gap-2">
                <Link href={`/perfis/${p.id}`} className="font-medium hover:text-emerald-800">
                  {p.nome}
                </Link>
                {p.padraoDoEscritorio && <Selo tom="verde">Padrão</Selo>}
              </div>
              <p className="text-xs text-stone-500">{p.naturezaOperacao}</p>
            </td>
            <td className="font-mono text-xs">
              {p.cfopInterno} / {p.cfopInterestadual}
            </td>
            <td className="text-xs">
              CST {p.icms.cst}
              {p.icms.cst === "00" && ` · ${percentual(p.icms.aliquotaInterna)} / ${percentual(p.icms.aliquotaInterestadual)}`}
            </td>
            <td className="text-xs">
              {p.pis.aliquota != null ? percentual(p.pis.aliquota) : `CST ${p.pis.cst}`} / {p.cofins.aliquota != null ? percentual(p.cofins.aliquota) : `CST ${p.cofins.cst}`}
            </td>
            <td className="font-mono text-xs">
              {p.ibsCbs?.cst} / {p.ibsCbs?.cClassTrib}
            </td>
            <td className="text-right">{usuario?.podeEscrever && <RemoverPerfil id={p.id!} nome={p.nome} />}</td>
          </tr>
        ))}
      </tbody>
    </Tabela>
  );
}
