import type { Metadata } from "next";
import { Suspense } from "react";
import { entrar } from "../acoes-sessao";
import { Botao } from "@/components/ui";

export const metadata: Metadata = { title: "Entrar" };

export default function Login({ searchParams }: PageProps<"/login">) {
  return (
    <main className="grid min-h-dvh place-items-center px-6">
      <div className="w-full max-w-sm">
        <p className="font-mono text-xs uppercase tracking-[0.2em] text-emerald-700">Razão</p>
        <h1 className="mt-3 text-2xl font-semibold tracking-tight">Contabilidade do escritório, do documento à apuração.</h1>
        <p className="mt-3 text-sm text-stone-600">
          Notas fiscais com CBS e IBS calculados pela calculadora oficial da Receita, lançamentos automáticos e apuração por competência.
        </p>
        <Suspense fallback={<Botao className="mt-8 w-full" disabled>Entrar</Botao>}>
          <FormularioEntrar searchParams={searchParams} />
        </Suspense>
        <p className="mt-6 text-xs text-stone-500">
          Ambiente local: <span className="font-mono">contador.tatui</span> ou <span className="font-mono">auditor.tatui</span>, senha <span className="font-mono">razao</span>.
        </p>
      </div>
    </main>
  );
}

async function FormularioEntrar({ searchParams }: { searchParams: PageProps<"/login">["searchParams"] }) {
  const { voltar } = await searchParams;
  return (
    <form action={entrar} className="mt-8">
      <input type="hidden" name="voltar" value={typeof voltar === "string" ? voltar : "/"} />
      <Botao type="submit" className="w-full">
        Entrar com Keycloak
      </Botao>
    </form>
  );
}
