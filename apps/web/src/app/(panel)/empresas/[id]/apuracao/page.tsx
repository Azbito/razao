import type { Metadata } from "next";
import { Suspense } from "react";
import { api, ErroApi, dados } from "@/lib/api/client";
import { usuarioAtual } from "@/lib/sessao";
import { COMPETENCIA, competencia, competenciaAtual, formatarDataHora, moeda } from "@/lib/formatos";
import { Carregando, Cartao, Selo, Vazio } from "@/components/ui";
import { SeletorCompetencia } from "@/components/seletor-competencia";
import { FecharCompetencia } from "./fechar";

export const metadata: Metadata = { title: "Apuração" };

export default function Apuracao(props: PageProps<"/empresas/[id]/apuracao">) {
  return (
    <Suspense fallback={<Carregando />}>
      <Conteudo {...props} />
    </Suspense>
  );
}

async function Conteudo({ params, searchParams }: PageProps<"/empresas/[id]/apuracao">) {
  const [{ id }, busca, usuario, cliente] = await Promise.all([params, searchParams, usuarioAtual(), api()]);
  const periodo = typeof busca.period === "string" && COMPETENCIA.test(busca.period) ? busca.period : competenciaAtual();
  const a = await cliente
    .GET("/api/companies/{companyId}/tax-periods/{period}", { params: { path: { companyId: id, period: periodo } } })
    .then(dados)
    .catch((e) => {
      if (e instanceof ErroApi && e.codigo === "APU-001") return null;
      throw e;
    });

  return (
    <div className="space-y-4">
      <SeletorCompetencia valor={periodo} />
      {!a ? (
        <Vazio>Nenhum documento em {competencia(periodo)}: a apuração começa com o primeiro documento.</Vazio>
      ) : (
        <>
          <div className="flex items-center gap-3 text-sm">
            <Selo tom={a.status === "FECHADA" ? "cinza" : "verde"}>{a.status === "FECHADA" ? "Fechada" : "Aberta"}</Selo>
            <span className="text-stone-500">
              {a.quantidadeDocumentos} documento(s){a.fechadaEm && ` · fechada em ${formatarDataHora(a.fechadaEm)}`}
            </span>
          </div>
          <div className="grid gap-4 md:grid-cols-2">
            <Quadro
              titulo="CBS (federal)"
              linhas={[
                ["Débito das vendas", a.debitoCbs],
                ["Crédito das compras", a.creditoCbs],
                ["Crédito do mês anterior", a.creditoAnteriorCbs],
              ]}
              recolher={a.cbsARecolher}
              saldo={a.saldoCredorCbs}
            />
            <Quadro
              titulo="IBS (estados e municípios)"
              linhas={[
                ["Débito das vendas", a.debitoIbs],
                ["Crédito das compras", a.creditoIbs],
                ["Crédito do mês anterior", a.creditoAnteriorIbs],
              ]}
              recolher={a.ibsARecolher}
              saldo={a.saldoCredorIbs}
            />
          </div>
          {a.status === "ABERTA" && usuario?.podeEscrever && <FecharCompetencia empresaId={id} periodo={periodo} />}
        </>
      )}
    </div>
  );
}

function Quadro({ titulo, linhas, recolher, saldo }: { titulo: string; linhas: [string, number | undefined][]; recolher?: number; saldo?: number }) {
  return (
    <Cartao titulo={titulo}>
      <dl className="space-y-2 text-sm">
        {linhas.map(([rotulo, valor]) => (
          <div key={rotulo} className="flex justify-between">
            <dt className="text-stone-600">{rotulo}</dt>
            <dd className="numero">{moeda(valor)}</dd>
          </div>
        ))}
        <div className="flex justify-between border-t border-stone-200 pt-2 font-semibold">
          <dt>A recolher</dt>
          <dd className="numero">{moeda(recolher)}</dd>
        </div>
        {Number(saldo) > 0 && (
          <div className="flex justify-between text-emerald-800">
            <dt>Saldo credor para o próximo mês</dt>
            <dd className="numero">{moeda(saldo)}</dd>
          </div>
        )}
      </dl>
    </Cartao>
  );
}
