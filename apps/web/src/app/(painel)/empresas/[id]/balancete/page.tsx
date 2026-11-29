import type { Metadata } from "next";
import { Suspense } from "react";
import { api, dados } from "@/lib/api/client";
import { COMPETENCIA, competenciaAtual, limitesDoMes, moeda } from "@/lib/formatos";
import { Alerta, Carregando, Tabela, Vazio } from "@/components/ui";
import { SeletorCompetencia } from "@/components/seletor-competencia";

export const metadata: Metadata = { title: "Balancete" };

export default function Balancete(props: PageProps<"/empresas/[id]/balancete">) {
  return (
    <Suspense fallback={<Carregando />}>
      <Conteudo {...props} />
    </Suspense>
  );
}

async function Conteudo({ params, searchParams }: PageProps<"/empresas/[id]/balancete">) {
  const [{ id }, busca, cliente] = await Promise.all([params, searchParams, api()]);
  const periodo = typeof busca.period === "string" && COMPETENCIA.test(busca.period) ? busca.period : competenciaAtual();
  const { de, ate } = limitesDoMes(periodo);
  const b = dados(await cliente.GET("/api/companies/{companyId}/trial-balance", { params: { path: { companyId: id }, query: { from: de, to: ate } } }));
  const contas = b.contas ?? [];
  return (
    <div className="space-y-4">
      <SeletorCompetencia valor={periodo} />
      {!b.balanceado && <Alerta titulo="Balancete não fecha: débitos diferentes de créditos." />}
      {contas.length === 0 ? (
        <Vazio>Sem movimento no período.</Vazio>
      ) : (
        <Tabela>
          <thead>
            <tr>
              <th>Conta</th>
              <th className="text-right">Saldo anterior</th>
              <th className="text-right">Débitos</th>
              <th className="text-right">Créditos</th>
              <th className="text-right">Saldo final</th>
            </tr>
          </thead>
          <tbody>
            {contas.map((c) => (
              <tr key={c.conta}>
                <td>
                  <span className="mr-2 font-mono text-xs text-stone-500">{c.conta}</span>
                  {c.nome}
                </td>
                <td className="numero text-right">{moeda(c.saldoAnterior)}</td>
                <td className="numero text-right">{moeda(c.debitos)}</td>
                <td className="numero text-right">{moeda(c.creditos)}</td>
                <td className="numero text-right font-medium">{moeda(c.saldoFinal)}</td>
              </tr>
            ))}
            <tr className="bg-stone-50 font-medium">
              <td>Totais</td>
              <td />
              <td className="numero text-right">{moeda(b.totalDebitos)}</td>
              <td className="numero text-right">{moeda(b.totalCreditos)}</td>
              <td />
            </tr>
          </tbody>
        </Tabela>
      )}
    </div>
  );
}
