"use client";

import { useActionState } from "react";
import { removerPerfil } from "./acoes";

export function RemoverPerfil({ id, nome }: { id: string; nome: string }) {
  const [estado, acao, pendente] = useActionState(removerPerfil.bind(null, id), null);
  return (
    <form
      action={acao}
      onSubmit={(e) => {
        if (!confirm(`Remover o perfil "${nome}"?`)) e.preventDefault();
      }}
      className="inline"
    >
      <button className="text-xs text-red-700 hover:underline disabled:opacity-50" disabled={pendente}>
        Remover
      </button>
      {estado && !estado.ok && (
        <span role="alert" className="block max-w-56 text-xs text-red-700">
          {estado.mensagem}
        </span>
      )}
    </form>
  );
}
