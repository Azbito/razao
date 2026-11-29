import type { Metadata } from "next";
import { Suspense } from "react";
import { api, dados } from "@/lib/api/client";
import { COMPETENCIA, competencia, competenciaAtual, formatarData, limitesDoMes, moeda } from "@/lib/formatos";
import { Carregando, Selo, Vazio } from "@/components/ui";
import { SeletorCompetencia } from "@/components/seletor-competencia";

export const metadata: Metadata = { title: "Lançamentos" };

const origens = { MANUAL: "Manual", DOCUMENTO_FISCAL: "Documento fiscal", APURACAO: "Apuração", ESTORNO: "Estorno" } as const;

export default function Lancamentos(props: PageProps<"/empresas/[id]/lancamentos">) {
  return (
    <Suspense fallback={<Carregando />}>
      <Lista {...props} />
    </Suspense>
  );
}

async function Lista({ params, searchParams }: PageProps<"/empresas/[id]/lancamentos">) {
  const [{ id }, busca, cliente] = await Promise.all([params, searchParams, api()]);
  const periodo = typeof busca.period === "string" && COMPETENCIA.test(busca.period) ? busca.period : competenciaAtual();
  const { de, ate } = limitesDoMes(periodo);
  const lancamentos = dados(
    await cliente.GET("/api/companies/{companyId}/journal-entries", { params: { path: { companyId: id }, query: { from: de, to: ate } } }),
  );
  return (
    <div className="space-y-4">
      <SeletorCompetencia valor={periodo} />
      {lancamentos.length === 0 ? (
        <Vazio>Nenhum lançamento em {competencia(periodo)}. Os automáticos aparecem alguns segundos depois do documento.</Vazio>
      ) : (
        <ul className="space-y-3">
          {lancamentos.map((l) => (
            <li key={l.id} className="rounded-lg border border-stone-200 bg-white">
              <div className="flex flex-wrap items-center gap-3 border-b border-stone-100 px-4 py-2.5 text-sm">
                <span className="numero text-stone-500">{formatarData(l.data)}</span>
                <span className="font-medium">{l.historico}</span>
                <Selo tom={l.origem === "ESTORNO" ? "vermelho" : l.origem === "MANUAL" ? "cinza" : "azul"}>{origens[l.origem ?? "MANUAL"]}</Selo>
              </div>
              <table className="w-full text-sm">
                <tbody>
                  {l.partidas?.map((p, i) => (
                    <tr key={i} className="border-t border-stone-50 first:border-0">
                      <td className="w-24 px-4 py-1.5 font-mono text-xs text-stone-500">{p.conta}</td>
                      <td className={p.tipo === "C" ? "px-4 py-1.5 pl-10 text-stone-600" : "px-4 py-1.5"}>{p.tipo === "D" ? "Débito" : "Crédito"}</td>
                      <td className="numero px-4 py-1.5 text-right">{moeda(p.valor)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
