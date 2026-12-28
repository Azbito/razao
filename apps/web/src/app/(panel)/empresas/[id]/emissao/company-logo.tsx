"use client";

import Image from "next/image";
import { useState } from "react";
import { removeLogo, uploadLogo } from "./logo-actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Card, Field, FileInput, cx } from "@/components/ui";

const MAX_BYTES = 2 * 1024 * 1024;

export function CompanyLogo({ companyId, url, readOnly }: { companyId: string; url: string | null; readOnly: boolean }) {
  const upload = useAction(uploadLogo.bind(null, companyId));
  const remove = useAction(removeLogo.bind(null, companyId));
  const [lastAction, setLastAction] = useState<"upload" | "remove">("upload");
  const [tooLarge, setTooLarge] = useState(false);
  const busy = upload.pending || remove.pending;

  return (
    <Card title="Logo">
      <div className="flex flex-wrap items-start gap-6">
        <div className={cx("grid size-24 shrink-0 place-items-center overflow-hidden rounded-notice border border-line text-xs text-muted", url ? "bg-white bg-clip-padding" : "bg-well")}>
          {/* URL assinada do bucket: o otimizador do Next guardaria uma cópia que perde a validade. */}
          {url ? <Image src={url} alt="Logo da empresa" width={96} height={96} unoptimized className="size-full object-contain" /> : "Sem logo"}
        </div>
        {!readOnly && (
          <div className="min-w-64 flex-1 space-y-3">
            <Form
              action={(form) => {
                setLastAction("upload");
                upload.action(form);
              }}
              className="flex flex-wrap items-start gap-3"
            >
              <Field label="Arquivo" hint="PNG, JPEG ou WebP, até 2 MB" error={tooLarge ? "O arquivo passa de 2 MB. Escolha um menor." : upload.errors?.file} className="w-full sm:w-80">
                <FileInput
                  name="file"
                  required
                  accept="image/png,image/jpeg,image/webp"
                  onChange={(event) => setTooLarge((event.target.files?.[0]?.size ?? 0) > MAX_BYTES)}
                />
              </Field>
              <SubmitButton pendingLabel="Enviando…" variant="secondary" className="sm:mt-6" disabled={tooLarge}>
                {url ? "Trocar logo" : "Enviar logo"}
              </SubmitButton>
            </Form>
            {url && (
              <Form
                action={(form) => {
                  setLastAction("remove");
                  remove.action(form);
                }}
                confirmation="Remover o logo da empresa? Para voltar, será preciso enviar o arquivo de novo."
              >
                <SubmitButton pendingLabel="Removendo…" variant="danger">
                  Remover logo
                </SubmitButton>
              </Form>
            )}
            {!busy && <ActionResult state={lastAction === "upload" ? upload.state : remove.state} />}
          </div>
        )}
      </div>
    </Card>
  );
}
