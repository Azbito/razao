"use client";

import Link from "next/link";
import { unstable_rethrow } from "next/navigation";
import { startTransition, useActionState, useRef, type ComponentProps, type SubmitEvent } from "react";
import { useFormStatus } from "react-dom";
import type { ActionFailure, ActionState } from "@/lib/action";
import { fieldLabel } from "@/lib/field-labels";
import { IDEMPOTENCY_FIELD } from "@/lib/form-data";
import { Alert, Button } from "./ui";

type FormAction = (form: FormData) => void;

/**
 * Handler de onSubmit que envia a Server Action sem apagar o que foi digitado.
 *
 * O React limpa os campos não controlados quando a action de um <form> termina, inclusive quando
 * ela devolve erro ou só uma prévia. Chamando a action aqui, dentro de uma transição, essa limpeza
 * não acontece, e o useFormStatus continua funcionando.
 */
export function submitKeepingValues(resolve: (submitter: HTMLElement | null) => FormAction) {
  return (event: SubmitEvent<HTMLFormElement>) => {
    if (event.defaultPrevented) return;
    event.preventDefault();
    const { submitter } = event.nativeEvent;
    const form = new FormData(event.currentTarget, submitter);
    const action = resolve(submitter);
    startTransition(() => action(form));
  };
}

type FormProps = Omit<ComponentProps<"form">, "action" | "onSubmit"> & {
  action: FormAction;
  /** Pergunta antes de enviar. Diz o que acontece e se dá para desfazer. */
  confirmation?: string;
};

/** <form> que mantém os campos preenchidos depois da resposta. Use no lugar de <form action>. */
export function Form({ action, confirmation, ...props }: FormProps) {
  const send = submitKeepingValues(() => action);
  return (
    <form
      action={action}
      onSubmit={(event) => {
        if (confirmation && !confirm(confirmation)) event.preventDefault();
        send(event);
      }}
      {...props}
    />
  );
}

/** Tudo o que vai no envio, para saber se ele é o mesmo do anterior. */
const fingerprint = (form: FormData) =>
  JSON.stringify([...form].map(([name, value]) => [name, value instanceof File ? `${value.name}:${value.size}:${value.lastModified}` : value]));

type ServerAction<T> = (state: ActionState<T>, form: FormData) => Promise<ActionState<T>>;

const NO_ANSWER: ActionFailure = {
  ok: false,
  message: "O Razão não respondeu a este envio. Confira sua conexão e envie de novo: o mesmo envio não entra duas vezes.",
};

/**
 * useActionState para as Server Actions deste app.
 *
 * O mesmo conteúdo reenviado (rede que caiu, clique duplo) leva a mesma chave de idempotência, e a API
 * devolve a primeira resposta em vez de criar outro registro. Mudou um campo, é outro envio. Se a conexão
 * cair, o formulário continua na tela com um aviso, em vez de dar lugar à página de erro.
 */
export function useAction<T = undefined>(serverAction: ServerAction<T>) {
  const last = useRef<{ content: string; key: string } | null>(null);
  const [state, action, pending] = useActionState<ActionState<T>, FormData>(async (previous, form) => {
    const content = fingerprint(form);
    if (last.current?.content !== content) last.current = { content, key: crypto.randomUUID() };
    form.set(IDEMPOTENCY_FIELD, last.current.key);
    try {
      const result = await serverAction(previous, form);
      if (result?.ok) last.current = null;
      return result;
    } catch (error) {
      unstable_rethrow(error); // redirect() e notFound() também chegam aqui como erro
      return NO_ANSWER;
    }
  }, null);
  return { state, action, pending, errors: state && !state.ok ? state.fields : undefined };
}

export function SubmitButton({ children, pendingLabel, ...props }: ComponentProps<typeof Button> & { pendingLabel: string }) {
  const { pending } = useFormStatus();
  return (
    <Button type="submit" {...props} disabled={pending || props.disabled}>
      {pending ? pendingLabel : children}
    </Button>
  );
}

/** Resultado de uma Server Action: erro com o código da API, ou a mensagem do que mudou. */
export function ActionResult<T>({ state }: { state: ActionState<T> }) {
  if (!state) return null;
  if (state.ok) return state.message ? <Alert tone="positive">{state.message}</Alert> : null;
  return <FailureAlert failure={state} />;
}

export function FailureAlert({ failure }: { failure: ActionFailure }) {
  if (failure.sessionExpired) {
    return (
      <Alert title={failure.message}>
        {/* Outra aba: entrar aqui trocaria de página e apagaria o formulário. */}
        <Link href="/login" target="_blank" className="font-medium underline underline-offset-2">
          Entrar em outra aba
        </Link>
        {" e envie de novo por esta."}
      </Alert>
    );
  }
  const fields = Object.entries(failure.fields ?? {})
    .filter(([, message]) => message !== failure.message)
    .map(([path, message]) => `${fieldLabel(path)}: ${message}`);
  const lines = [...new Set([...fields, ...(failure.details ?? [])])];
  return (
    // O texto do GER-001 manda olhar "errors", que é um campo do JSON. Aqui a lista está logo abaixo.
    <Alert title={failure.code === "GER-001" ? "Corrija os campos abaixo e envie de novo." : failure.message}>
      {lines.length > 0 && (
        <ul className="list-inside list-disc">
          {lines.map((line) => (
            <li key={line}>{line}</li>
          ))}
        </ul>
      )}
      {failure.code && (
        // Outra aba: abrir o catálogo aqui perderia o formulário preenchido.
        <Link href={`/erros?code=${failure.code}`} target="_blank" className="mt-1 inline-block font-mono text-xs underline underline-offset-2">
          {failure.code}
        </Link>
      )}
    </Alert>
  );
}
