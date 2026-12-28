import "server-only";
import { cache } from "react";
import createClient from "openapi-fetch";
import { notFound, redirect } from "next/navigation";
import { auth } from "@/auth";
import type { components, paths } from "./schema";

export type Schemas = components["schemas"];
export type Problem = Schemas["Problem"];

/** Erro da API (RFC 9457) com o código estável do catálogo (ex.: EMI-004). */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly problem: Problem,
  ) {
    super(`${problem.code}: ${problem.detail}`);
  }

  get code() {
    return this.problem.code;
  }
}

/** A sessão acabou no meio de um envio. A tela avisa sem perder o que foi digitado. */
export class SessionExpiredError extends Error {}

const accessToken = cache(async () => {
  const session = await auth();
  return session?.accessToken && !session.error ? session.accessToken : null;
});

/**
 * Cliente tipado da API Java, gerado do OpenAPI (pnpm api:gen). Só roda no servidor e sempre
 * com o token do usuário: o isolamento por escritório é garantido pela API, não por este app.
 */
function clientWith(token: string, idempotencyKey?: string) {
  return createClient<paths>({
    baseUrl: process.env.RAZAO_API_URL ?? "http://localhost:8080",
    headers: {
      Authorization: `Bearer ${token}`,
      "Accept-Language": "pt-BR",
      // Reenviar o mesmo formulário não emite uma segunda nota.
      ...(idempotencyKey ? { "Idempotency-Key": idempotencyKey } : {}),
    },
  });
}

export type ApiClient = ReturnType<typeof clientWith>;

/** Para páginas: sem sessão, vai para o login. */
export async function api(): Promise<ApiClient> {
  const token = await accessToken();
  if (!token) redirect("/login");
  return clientWith(token);
}

/** Para Server Actions: sem sessão, lança SessionExpiredError e o formulário continua preenchido. */
export async function actionApi(idempotencyKey?: string): Promise<ApiClient> {
  const token = await accessToken();
  if (!token) throw new SessionExpiredError();
  return clientWith(token, idempotencyKey);
}

/**
 * Corpo multipart. O contrato descreve arquivo como texto, então o `body` só cumpre o tipo; quem vai
 * na requisição é o FormData, e o fetch põe o Content-Type com o separador.
 */
export function multipart<const T extends Record<string, string | Blob | Blob[]>>(parts: T) {
  const payload = new FormData();
  for (const [name, value] of Object.entries(parts)) {
    for (const part of Array.isArray(value) ? value : [value]) payload.append(name, part);
  }
  return { body: multipartShape(parts), bodySerializer: () => payload };
}

type MultipartShape<T> = { [K in keyof T]: T[K] extends unknown[] ? string[] : string };

function multipartShape<T extends Record<string, unknown>>(parts: T): MultipartShape<T>;
function multipartShape(parts: Record<string, unknown>) {
  return Object.fromEntries(Object.entries(parts).map(([name, value]) => [name, Array.isArray(value) ? [] : ""]));
}

type Result<T> = { data?: T; error?: unknown; response: Response };

function isProblem(value: unknown): value is Problem {
  return typeof value === "object" && value !== null && "code" in value && "detail" in value;
}

/** O erro de uma resposta, ou null se deu certo. */
export function problemOf({ error, response }: Result<unknown>): Problem | null {
  if (response.ok) return null;
  if (isProblem(error)) return error;
  return { title: response.statusText, status: response.status, detail: "O servidor do Razão respondeu sem dizer o motivo. Tente de novo em instantes.", code: "GER-999" };
}

/** Confere uma resposta sem corpo (204) ou lança ApiError. */
export function ensureOk(result: Result<unknown>): void {
  const problem = problemOf(result);
  if (problem) throw new ApiError(result.response.status, problem);
}

/** Devolve o corpo ou lança ApiError. Para Server Actions. */
export function unwrap<T>(result: Result<T>): T {
  ensureOk(result);
  if (result.data === undefined) throw new Error(`Resposta vazia de ${result.response.url}`);
  return result.data;
}

/** Para páginas: 401 volta ao login, 403 avisa que a função não inclui aquilo, e registro que não existe (ou endereço malformado) vira "não encontrado". */
export function load<T>(result: Result<T>): T {
  const { status } = result.response;
  if (status === 401) redirect("/login");
  if (status === 403) redirect("/sem-acesso");
  if (status === 404 || (status === 400 && problemOf(result)?.code === "GER-008")) notFound();
  return unwrap(result);
}

/** Como load, mas a ausência esperada (ex.: empresa sem certificado) devolve null. */
export function loadOrNull<T>(result: Result<T>, absentCode: Problem["code"]): T | null {
  return problemOf(result)?.code === absentCode ? null : load(result);
}
