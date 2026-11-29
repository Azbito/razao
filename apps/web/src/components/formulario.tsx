"use client";

import { useFormStatus } from "react-dom";
import type { ComponentProps } from "react";
import { Alerta, Botao } from "./ui";

export function BotaoEnviar({ children, pendente, ...props }: ComponentProps<typeof Botao> & { pendente?: string }) {
  const { pending } = useFormStatus();
  return (
    <Botao type="submit" disabled={pending || props.disabled} {...props}>
      {pending ? (pendente ?? "Enviando…") : children}
    </Botao>
  );
}

type Estado = { ok: boolean; codigo?: string; mensagem?: string } | null;

/** Mostra o resultado de uma Server Action: erro com o código da API ou sucesso. */
export function ResultadoAcao({ estado }: { estado: Estado }) {
  if (!estado) return null;
  if (estado.ok) {
    return estado.mensagem ? <Alerta tom="sucesso">{estado.mensagem}</Alerta> : null;
  }
  return (
    <Alerta titulo={estado.mensagem}>
      <span className="font-mono text-xs opacity-70">{estado.codigo}</span>
    </Alerta>
  );
}
