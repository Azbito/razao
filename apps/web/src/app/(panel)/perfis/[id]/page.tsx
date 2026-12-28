import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, dados } from "@/lib/api/client";
import { Carregando, Titulo } from "@/components/ui";
import { FormularioPerfil } from "../formulario-perfil";

export const metadata: Metadata = { title: "Perfil de emissão" };

export default function EditarPerfil({ params }: PageProps<"/perfis/[id]">) {
  return (
    <div className="space-y-6">
      <Link href="/perfis" className="text-xs text-stone-500 hover:text-stone-800">
        ← Perfis de emissão
      </Link>
      <Suspense fallback={<Carregando linhas={6} />}>
        <Conteudo params={params} />
      </Suspense>
    </div>
  );
}

async function Conteudo({ params }: { params: PageProps<"/perfis/[id]">["params"] }) {
  const { id } = await params;
  const perfil = dados(await (await api()).GET("/api/invoice-profiles/{id}", { params: { path: { id } } }));
  return (
    <>
      <Titulo subtitulo="Notas já emitidas não mudam.">{perfil.nome}</Titulo>
      <FormularioPerfil id={id} atual={perfil} />
    </>
  );
}
