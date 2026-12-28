"use client";

import { useState } from "react";
import { removeCertificate, uploadCertificate } from "./certificate-actions";
import { ActionResult, Form, SubmitButton, useAction } from "@/components/form";
import { Badge, Card, Fact, Facts, Field, FileInput, Input } from "@/components/ui";
import { formatDate, formatDateTime, formatTaxId } from "@/lib/format";
import type { Schemas } from "@/lib/api/client";

type Certificate = Schemas["CompanyCertificateView"];

export function CompanyCertificate({ companyId, certificate, readOnly }: { companyId: string; certificate: Certificate | null; readOnly: boolean }) {
  const upload = useAction(uploadCertificate.bind(null, companyId));
  const remove = useAction(removeCertificate.bind(null, companyId));
  const [lastAction, setLastAction] = useState<"upload" | "remove">("upload");
  const busy = upload.pending || remove.pending;

  return (
    <Card
      title="Certificado digital A1"
      actions={certificate && <Badge tone={certificate.expired ? "danger" : "positive"}>{certificate.expired ? "Vencido" : "Valendo"}</Badge>}
    >
      <div className="space-y-5">
        {certificate ? (
          <Facts>
            <Fact label="Titular" wide>
              {certificate.subject}
              <span className="block font-mono text-xs text-muted">{formatTaxId(certificate.taxId)}</span>
            </Fact>
            <Fact label="Emitido por">{certificate.issuer}</Fact>
            <Fact label="Validade">
              {formatDate(certificate.validFrom)} a {formatDate(certificate.validTo)}
            </Fact>
            <Fact label="Enviado por" wide>
              {certificate.uploadedBy}, em {formatDateTime(certificate.uploadedAt)}
            </Fact>
          </Facts>
        ) : (
          <p className="max-w-[75ch] text-sm text-muted">
            A SEFAZ só aceita nota assinada. Envie o e-CNPJ A1 da empresa (arquivo .pfx ou .p12). O da matriz serve para as filiais.
          </p>
        )}
        {!readOnly && (
          <div className="space-y-3">
            <Form
              // Enviado, o formulário volta vazio: a senha não fica na tela.
              key={certificate?.uploadedAt}
              action={(form) => {
                setLastAction("upload");
                upload.action(form);
              }}
              className="flex flex-wrap items-start gap-3"
            >
              <Field label="Arquivo" hint=".pfx ou .p12" error={upload.errors?.file} className="w-full sm:w-80">
                <FileInput name="file" required accept=".pfx,.p12,application/x-pkcs12" />
              </Field>
              <Field label="Senha do certificado" hint="Guardada cifrada" error={upload.errors?.password} className="w-full sm:w-56">
                <Input name="password" type="password" required autoComplete="off" />
              </Field>
              <SubmitButton pendingLabel="Conferindo…" variant="secondary" className="sm:mt-6">
                {certificate ? "Trocar certificado" : "Enviar certificado"}
              </SubmitButton>
            </Form>
            {certificate && (
              <Form
                action={(form) => {
                  setLastAction("remove");
                  remove.action(form);
                }}
                confirmation="Remover o certificado? A empresa deixa de emitir notas até receber outro. O arquivo não volta: será preciso enviá-lo de novo."
              >
                <SubmitButton pendingLabel="Removendo…" variant="danger">
                  Remover certificado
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
