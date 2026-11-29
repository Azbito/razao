import type { Metadata } from "next";
import { Suspense } from "react";
import { api, dados } from "@/lib/api/client";
import { usuarioAtual } from "@/lib/sessao";
import { COMPETENCIA, competencia, competenciaAtual, documentoFederal, formatarDataHora, moeda } from "@/lib/formatos";
import { Alerta, Carregando, LinkBotao, Selo, Tabela, Vazio } from "@/components/ui";
import { SeletorCompetencia } from "@/components/seletor-competencia";

export const metadata: Metadata = { title: "Notas fiscais" };

export default function Notas(props: PageProps<"/empresas/[id]/notas">) {
  return (
    <Suspense fallback={<Carregando />}>
      <ListaNotas {...props} />
    </Suspense>
  );
}

async function ListaNotas({ params, searchParams }: PageProps<"/empresas/[id]/notas">) {
  const [{ id }, busca, usuario, cliente] = await Promise.all([params, searchParams, usuarioAtual(), api()]);
  const periodo = typeof busca.period === "string" && COMPETENCIA.test(busca.period) ? busca.period : competenciaAtual();
  const notas = dados(await cliente.GET("/api/companies/{companyId}/invoices", { params: { path: { companyId: id }, query: { period: periodo } } }));
  const emitida = typeof busca.emitida === "string" ? busca.emitida : null;

  return (
    <div className="space-y-4">
      {emitida && <Alerta tom="sucesso" titulo={`NF-e nº ${emitida} autorizada.`}>O documento de saída, o lançamento contábil e a apuração já foram atualizados.</Alerta>}
      <div className="flex flex-wrap items-end justify-between gap-4">
        <SeletorCompetencia valor={periodo} />
        {usuario?.podeEscrever && <LinkBotao href={`/empresas/${id}/notas/nova`}>Emitir NF-e</LinkBotao>}
      </div>
      {notas.length === 0 ? (
        <Vazio>Nenhuma NF-e emitida em {competencia(periodo)}.</Vazio>
      ) : (
        <Tabela>
          <thead>
            <tr>
              <th>Nº / série</th>
              <th>Destinatário</th>
              <th>Emitida em</th>
              <th className="text-right">Valor</th>
              <th className="text-right">CBS</th>
              <th className="text-right">IBS</th>
              <th>Situação</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {notas.map((n) => (
              <tr key={n.id}>
                <td className="numero font-medium">
                  {n.numero} <span className="text-stone-400">/ {n.serie}</span>
                </td>
                <td>
                  <p>{n.destinatario?.nome}</p>
                  <p className="font-mono text-xs text-stone-500">{documentoFederal(n.destinatario?.documento ?? "")}</p>
                </td>
                <td className="numero">{formatarDataHora(n.emitidaEm)}</td>
                <td className="numero text-right">{moeda(n.valorTotal)}</td>
                <td className="numero text-right">{moeda(n.cbs)}</td>
                <td className="numero text-right">{moeda(n.ibs)}</td>
                <td>
                  <div className="flex flex-col items-start gap-1">
                    <Selo tom="verde">Autorizada</Selo>
                    {n.ambiente === "HOMOLOGACAO" && <Selo tom="ambar">Homologação</Selo>}
                  </div>
                </td>
                <td className="text-right">
                  <a href={`/notas/${n.id}/xml`} className="text-xs font-medium text-emerald-800 hover:underline" title={n.chaveAcesso}>
                    XML
                  </a>
                </td>
              </tr>
            ))}
          </tbody>
        </Tabela>
      )}
    </div>
  );
}
