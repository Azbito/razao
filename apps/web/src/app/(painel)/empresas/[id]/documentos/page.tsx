import type { Metadata } from "next";
import { Suspense } from "react";
import { api, dados } from "@/lib/api/client";
import { COMPETENCIA, competencia, competenciaAtual, formatarDataHora, moeda } from "@/lib/formatos";
import { Carregando, Selo, Tabela, Vazio } from "@/components/ui";
import { SeletorCompetencia } from "@/components/seletor-competencia";

export const metadata: Metadata = { title: "Documentos fiscais" };

export default function Documentos(props: PageProps<"/empresas/[id]/documentos">) {
  return (
    <Suspense fallback={<Carregando />}>
      <Lista {...props} />
    </Suspense>
  );
}

async function Lista({ params, searchParams }: PageProps<"/empresas/[id]/documentos">) {
  const [{ id }, busca, cliente] = await Promise.all([params, searchParams, api()]);
  const periodo = typeof busca.period === "string" && COMPETENCIA.test(busca.period) ? busca.period : competenciaAtual();
  const documentos = dados(await cliente.GET("/api/companies/{companyId}/documents", { params: { path: { companyId: id }, query: { period: periodo } } }));
  return (
    <div className="space-y-4">
      <SeletorCompetencia valor={periodo} />
      {documentos.length === 0 ? (
        <Vazio>Nenhum documento fiscal em {competencia(periodo)}.</Vazio>
      ) : (
        <Tabela>
          <thead>
            <tr>
              <th>Tipo</th>
              <th>Número</th>
              <th>Emitido em</th>
              <th className="text-right">Operação</th>
              <th className="text-right">CBS</th>
              <th className="text-right">IBS</th>
              <th className="text-right">IS</th>
            </tr>
          </thead>
          <tbody>
            {documentos.map((d) => (
              <tr key={d.id}>
                <td>
                  <Selo tom={d.tipo === "SAIDA" ? "verde" : "azul"}>{d.tipo === "SAIDA" ? "Saída" : "Entrada"}</Selo>
                  {d.calculoSimulado && <span className="ml-2 text-xs text-amber-700">simulado</span>}
                </td>
                <td className="font-mono text-xs">
                  {d.modelo} · {d.numero}
                </td>
                <td className="numero">{formatarDataHora(d.emitidoEm)}</td>
                <td className="numero text-right">{moeda(d.valorOperacao)}</td>
                <td className="numero text-right">{moeda(d.cbs)}</td>
                <td className="numero text-right">{moeda(Number(d.ibsUf ?? 0) + Number(d.ibsMunicipio ?? 0))}</td>
                <td className="numero text-right">{moeda(d.impostoSeletivo)}</td>
              </tr>
            ))}
          </tbody>
        </Tabela>
      )}
    </div>
  );
}
