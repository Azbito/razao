import "server-only";
import createClient from "openapi-fetch";
import { redirect } from "next/navigation";
import { auth } from "@/auth";
import type { components, paths } from "./schema";

export type Esquemas = components["schemas"];
export type Problema = Esquemas["Problema"];

/** Erro da API (RFC 9457) com o código estável do catálogo (ex.: EMI-004). */
export class ErroApi extends Error {
  constructor(
    readonly status: number,
    readonly problema: Problema,
  ) {
    super(`${problema.code}: ${problema.detail}`);
  }

  get codigo() {
    return this.problema.code;
  }
}

/**
 * Cliente tipado da API Java, gerado do OpenAPI (pnpm api:gen). Só roda no servidor e sempre
 * com o token do usuário: o isolamento por escritório é garantido pela API, não por este app.
 */
export async function api() {
  const sessao = await auth();
  if (!sessao?.accessToken || sessao.erro) {
    redirect("/login");
  }
  return createClient<paths>({
    baseUrl: process.env.RAZAO_API_URL ?? "http://localhost:8080",
    headers: {
      Authorization: `Bearer ${sessao.accessToken}`,
      "Accept-Language": "pt-BR",
    },
  });
}

/** Desembrulha a resposta do openapi-fetch: devolve o corpo ou lança ErroApi. */
export function dados<T>(resultado: { data?: T; error?: unknown; response: Response }): T {
  if (resultado.response.status === 401) {
    redirect("/login");
  }
  if (resultado.error !== undefined || !resultado.response.ok) {
    throw new ErroApi(resultado.response.status, comoProblema(resultado.error, resultado.response));
  }
  return resultado.data as T;
}

function comoProblema(erro: unknown, resposta: Response): Problema {
  if (erro && typeof erro === "object" && "code" in erro) {
    return erro as Problema;
  }
  return {
    type: "about:blank",
    title: resposta.statusText,
    status: resposta.status,
    detail: "A API respondeu sem detalhes.",
    code: "GER-999",
  } as Problema;
}
