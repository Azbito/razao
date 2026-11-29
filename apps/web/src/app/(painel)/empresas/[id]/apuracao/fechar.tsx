"use client";

import { useActionState } from "react";
import { fecharCompetencia } from "./acoes";
import { BotaoEnviar, ResultadoAcao } from "@/components/formulario";

export function FecharCompetencia({ empresaId, periodo }: { empresaId: string; periodo: string }) {
  const [estado, acao] = useActionState(fecharCompetencia.bind(null, empresaId, periodo), null);
  return (
    <form
      action={acao}
      onSubmit={(e) => {
        if (!confirm("Fechar a competência? Depois disso ela não recebe mais documentos.")) e.preventDefault();
      }}
      className="space-y-3"
    >
      <ResultadoAcao estado={estado} />
      <BotaoEnviar pendente="Fechando…">Fechar competência</BotaoEnviar>
    </form>
  );
}
