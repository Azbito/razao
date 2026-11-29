"use client";

import { Alerta, Botao } from "@/components/ui";

export default function Erro({ error, reset }: { error: Error & { digest?: string }; reset: () => void }) {
  return (
    <div className="space-y-4">
      <Alerta titulo="Não foi possível carregar esta página.">
        {error.message.match(/^[A-Z]{3}-\d{3}/) ? error.message : "Tente de novo. Se continuar, confira se a API está no ar."}
      </Alerta>
      <Botao variante="secundario" onClick={reset}>
        Tentar de novo
      </Botao>
    </div>
  );
}
