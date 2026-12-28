import Link from "next/link";
import { Suspense } from "react";
import { api, dados } from "@/lib/api/client";
import { cnpj } from "@/lib/formatos";
import { Selo } from "@/components/ui";
import { Abas } from "./abas";

export default function LayoutEmpresa({ children, params }: LayoutProps<"/empresas/[id]">) {
  return (
    <div className="space-y-6">
      <div className="space-y-4">
        <Link href="/empresas" className="text-xs text-stone-500 hover:text-stone-800">
          ← Empresas
        </Link>
        <Suspense fallback={<div className="h-12 w-80 animate-pulse rounded-md bg-stone-200/70" />}>
          <Cabecalho params={params} />
        </Suspense>
      </div>
      {children}
    </div>
  );
}

async function Cabecalho({ params }: { params: LayoutProps<"/empresas/[id]">["params"] }) {
  const { id } = await params;
  const empresa = dados(await (await api()).GET("/api/companies/{id}", { params: { path: { id } } }));
  return (
    <>
      <div className="flex flex-wrap items-center gap-3">
        <h1 className="text-xl font-semibold tracking-tight">{empresa.razaoSocial}</h1>
        <Selo tom={empresa.regime === "REGULAR" ? "verde" : "ambar"}>{empresa.regime === "REGULAR" ? "Regime regular" : "Simples Nacional"}</Selo>
      </div>
      <p className="font-mono text-xs text-stone-500">
        {cnpj(empresa.cnpj!)} · {empresa.uf}
      </p>
      <Abas empresaId={id} />
    </>
  );
}
