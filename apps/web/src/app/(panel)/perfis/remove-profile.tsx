"use client";

import { removeProfile } from "./actions";
import { Form, useAction } from "@/components/form";

export function RemoveProfile({ id, name }: { id: string; name: string }) {
  const { state, action, pending } = useAction(removeProfile.bind(null, id));
  return (
    <Form action={action} confirmation={`Remover o perfil “${name}”? As notas já emitidas não mudam. Não dá para desfazer.`} className="inline">
      <button className="text-xs text-danger underline-offset-4 hover:underline disabled:opacity-50" disabled={pending} aria-label={`Remover o perfil ${name}`}>
        {pending ? "Removendo…" : "Remover"}
      </button>
      {state && !state.ok && (
        <span role="alert" className="block max-w-56 text-xs text-danger">
          {state.message}
        </span>
      )}
    </Form>
  );
}
