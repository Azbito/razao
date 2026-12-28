import "server-only";
import { ErroApi } from "@/lib/api/client";

/** Estado devolvido pelas Server Actions para os formulários (useActionState). */
export type EstadoAcao<T = undefined> =
  | { ok: true; dados?: T; mensagem?: string }
  | { ok: false; codigo: string; mensagem: string; campos?: Record<string, string>; detalhes?: unknown[] }
  | null;

/**
 * Converte o erro da API em estado de formulário: código + mensagem já traduzida pela API e,
 * no GER-001, o erro de cada campo.
 */
export function falha(erro: unknown): EstadoAcao<never> {
  if (erro instanceof ErroApi) {
    const p = erro.problema;
    const campos = Object.fromEntries((p.errors ?? []).map((e) => [e.field ?? "", e.message ?? ""]));
    return { ok: false, codigo: p.code, mensagem: p.detail, campos, detalhes: p.details };
  }
  throw erro;
}
