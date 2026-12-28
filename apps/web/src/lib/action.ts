import "server-only";
import { actionApi, ApiError, SessionExpiredError, type ApiClient } from "@/lib/api/client";
import { IDEMPOTENCY_FIELD } from "@/lib/form-data";

export type ActionFailure = {
  ok: false;
  message: string;
  code?: string;
  /** Erro por campo, com o caminho do contrato: items[0].unitPrice */
  fields?: Record<string, string>;
  details?: string[];
  sessionExpired?: boolean;
};

/** Estado devolvido pelas Server Actions para os formulários (useActionState). */
export type ActionState<T = undefined> = { ok: true; data?: T; message?: string } | ActionFailure | null;

const UUID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;

/** A calculadora da Receita e a SEFAZ devolvem texto ou objetos; ficam só os textos que dizem algo a quem lê. */
function detailText(detail: unknown): string | null {
  const texts = (typeof detail === "object" && detail !== null ? Object.values(detail) : [detail])
    .filter((value) => typeof value === "string" || typeof value === "number")
    .map(String)
    .filter((value) => !UUID.test(value));
  return texts.length > 0 ? texts.join(" · ") : null;
}

function failure(error: unknown): ActionFailure {
  if (error instanceof SessionExpiredError || (error instanceof ApiError && error.status === 401)) {
    return { ok: false, sessionExpired: true, message: "Sua sessão acabou. O que você preencheu continua aqui." };
  }
  if (error instanceof ApiError) {
    const { problem } = error;
    const fields = Object.fromEntries((problem.errors ?? []).map(({ field, message }) => [field, message]));
    if (problem.field) fields[problem.field] ??= problem.detail;
    const details = (problem.details ?? []).map(detailText).filter((text) => text !== null);
    return { ok: false, code: problem.code, message: problem.detail, fields, details };
  }
  if (error instanceof TypeError && error.message === "fetch failed") {
    return { ok: false, message: "O servidor do Razão não respondeu. Envie de novo em instantes: o mesmo envio não entra duas vezes." };
  }
  throw error;
}

/** Chama a API numa Server Action. Erro da API vira estado de formulário, com o código e o erro de cada campo. */
export async function act<T>(form: FormData | null, work: (client: ApiClient) => Promise<T>): Promise<{ ok: true; value: T } | ActionFailure> {
  try {
    const key = form?.get(IDEMPOTENCY_FIELD);
    return { ok: true, value: await work(await actionApi(typeof key === "string" ? key : undefined)) };
  } catch (error) {
    return failure(error);
  }
}
