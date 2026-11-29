import { Suspense } from "react";
import { sair } from "../acoes-sessao";
import { usuarioAtual } from "@/lib/sessao";
import { Navegacao } from "./navegacao";
import { Selo } from "@/components/ui";

export default function LayoutPainel({ children }: { children: React.ReactNode }) {
  return (
    <div className="md:grid md:min-h-dvh md:grid-cols-[15rem_1fr]">
      <aside className="flex flex-col gap-6 border-b border-stone-200 bg-stone-100/70 p-4 md:border-r md:border-b-0">
        <div className="px-3">
          <p className="font-mono text-xs uppercase tracking-[0.2em] text-emerald-700">Razão</p>
          <p className="text-xs text-stone-500">Escritório contábil</p>
        </div>
        <Navegacao />
        <div className="mt-auto">
          <Suspense fallback={<div className="h-14 animate-pulse rounded-md bg-stone-200/70" />}>
            <MenuUsuario />
          </Suspense>
        </div>
      </aside>
      <main className="mx-auto w-full max-w-6xl p-6 md:p-10">{children}</main>
    </div>
  );
}

async function MenuUsuario() {
  const usuario = await usuarioAtual();
  if (!usuario) return null;
  return (
    <div className="rounded-md bg-white p-3 ring-1 ring-stone-200">
      <p className="truncate text-sm font-medium">{usuario.nome}</p>
      <div className="mt-1 flex items-center justify-between">
        <Selo tom={usuario.podeEscrever ? "verde" : "azul"}>{usuario.podeEscrever ? "Contador" : "Auditor"}</Selo>
        <form action={sair}>
          <button className="text-xs text-stone-500 hover:text-stone-900">Sair</button>
        </form>
      </div>
    </div>
  );
}
