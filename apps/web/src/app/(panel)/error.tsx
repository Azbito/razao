"use client";

import { Button, PageTitle } from "@/components/ui";

/** Em produção o Next troca a mensagem do erro por um código; o detalhe fica no log do servidor. */
export default function PanelError({ error, reset }: { error: Error & { digest?: string }; reset: () => void }) {
  return (
    <div className="space-y-4">
      <PageTitle
        subtitle={
          <>
            O servidor do Razão não respondeu ou respondeu com erro. Tente de novo em instantes.
            {error.digest && (
              <>
                {" "}
                Se continuar, informe o código <span className="font-mono text-xs">{error.digest}</span> ao suporte.
              </>
            )}
          </>
        }
      >
        Esta página não carregou
      </PageTitle>
      <Button variant="secondary" onClick={reset}>
        Carregar de novo
      </Button>
    </div>
  );
}
