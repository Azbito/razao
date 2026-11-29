import type { Metadata } from "next";
import Link from "next/link";
import { Titulo } from "@/components/ui";
import { FormularioPerfil } from "../formulario-perfil";

export const metadata: Metadata = { title: "Novo perfil de emissão" };

export default function NovoPerfil() {
  return (
    <div className="space-y-6">
      <Link href="/perfis" className="text-xs text-stone-500 hover:text-stone-800">
        ← Perfis de emissão
      </Link>
      <Titulo subtitulo="Campos já vêm com os valores mais comuns para venda de mercadoria.">Novo perfil de emissão</Titulo>
      <FormularioPerfil id={null} />
    </div>
  );
}
