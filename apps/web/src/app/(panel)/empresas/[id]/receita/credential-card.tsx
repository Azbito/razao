"use client";

import { useState } from "react";
import { removeCredential, saveCredential } from "./actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Card, Fact, Facts, Field, Input } from "@/components/ui";
import { formatDateTime } from "@/lib/format";
import type { Schemas } from "@/lib/api/client";

type Credential = Schemas["AuthorityCredentialView"];

export function CredentialCard({ companyId, credential, readOnly }: { companyId: string; credential: Credential | null; readOnly: boolean }) {
  const save = useAction(saveCredential.bind(null, companyId));
  const remove = useAction(removeCredential.bind(null, companyId));
  const [lastAction, setLastAction] = useState<"save" | "remove">("save");
  const busy = save.pending || remove.pending;

  return (
    <Card title="Credencial da Receita">
      <div className="space-y-5">
        {credential ? (
          <Facts>
            <Fact label="client_id" wide>
              <span className="font-mono text-xs">{credential.clientId}</span>
            </Fact>
            <Fact label="Guardada por" wide>
              {credential.savedBy}, em {formatDateTime(credential.savedAt)}
            </Fact>
          </Facts>
        ) : (
          <div className="max-w-[75ch] space-y-2 text-sm text-muted">
            <p>
              Com ela o Razão lê todo dia o que a Receita tem em nome desta empresa, confirma os créditos já liberados e gera o DARF da CBS. A da matriz serve para
              as filiais.
            </p>
            <p>
              Para gerar, entre em{" "}
              <a href="https://servicos.receitafederal.gov.br" target="_blank" rel="noreferrer" className="font-medium text-link underline underline-offset-2">
                servicos.receitafederal.gov.br
              </a>{" "}
              com o e-CNPJ da empresa, ou com a sua conta gov.br se você tiver procuração, e abra o serviço Gerar Credencial de Acesso para API.
            </p>
          </div>
        )}
        {!readOnly && (
          <div className="space-y-3">
            <Form
              // Guardada, o formulário volta vazio: o segredo não fica na tela.
              key={credential?.savedAt}
              action={(form) => {
                setLastAction("save");
                save.action(form);
              }}
              className="flex flex-wrap items-start gap-3"
            >
              <Field label="client_id" error={save.errors?.clientId} className="w-full sm:w-72">
                <Input name="clientId" required maxLength={200} autoComplete="off" spellCheck={false} />
              </Field>
              <Field label="client_secret" hint="Guardado cifrado" error={save.errors?.clientSecret} className="w-full sm:w-72">
                <Input name="clientSecret" type="password" required maxLength={500} autoComplete="off" />
              </Field>
              <SubmitButton pendingLabel="Testando…" variant={credential ? "secondary" : "primary"} className="sm:mt-6">
                {credential ? "Trocar credencial" : "Guardar credencial"}
              </SubmitButton>
            </Form>
            {credential && (
              <Form
                action={(form) => {
                  setLastAction("remove");
                  remove.action(form);
                }}
                confirmation="Remover a credencial? A conferência diária para e os créditos voltam a depender da sua confirmação. O que já foi conferido fica."
              >
                <SubmitButton pendingLabel="Removendo…" variant="danger">
                  Remover credencial
                </SubmitButton>
              </Form>
            )}
            {!busy && <ActionResult state={lastAction === "save" ? save.state : remove.state} />}
          </div>
        )}
      </div>
    </Card>
  );
}
