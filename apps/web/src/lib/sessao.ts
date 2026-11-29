import "server-only";
import { auth } from "@/auth";

export type Usuario = { nome: string; email?: string; papeis: string[]; podeEscrever: boolean };

/** Só o que a interface precisa, sem tokens. */
export async function usuarioAtual(): Promise<Usuario | null> {
  const sessao = await auth();
  if (!sessao?.user) return null;
  return {
    nome: sessao.user.name ?? sessao.user.email ?? "Usuário",
    email: sessao.user.email ?? undefined,
    papeis: sessao.papeis,
    podeEscrever: sessao.papeis.includes("CONTADOR"),
  };
}
