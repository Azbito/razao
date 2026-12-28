"use client";

import { useFormStatus } from "react-dom";
import { ArrowUpRight, LoaderCircle } from "lucide-react";

export function SignInButton({ disabled = false }: { disabled?: boolean }) {
  const { pending } = useFormStatus();
  const busy = pending || disabled;
  return (
    <button
      type="submit"
      disabled={busy}
      aria-busy={pending}
      className="group flex w-full items-center justify-between rounded-full bg-accent py-2 pr-2 pl-6 text-[0.95rem] font-semibold text-on-accent transition-colors duration-200 hover:bg-accent-strong disabled:cursor-progress disabled:hover:bg-accent"
    >
      {pending ? "Abrindo o Keycloak…" : "Entrar com Keycloak"}
      <span className="grid size-10 place-items-center rounded-full bg-on-accent text-accent transition-transform duration-[260ms] ease-[var(--ease-out-soft)] group-enabled:group-hover:translate-x-0.5 group-enabled:group-hover:-translate-y-0.5 motion-reduce:transition-none">
        {pending ? (
          <LoaderCircle aria-hidden="true" strokeWidth={2} className="size-4.5 animate-spin motion-reduce:animate-none" />
        ) : (
          <ArrowUpRight aria-hidden="true" strokeWidth={2} className="size-4.5" />
        )}
      </span>
    </button>
  );
}
