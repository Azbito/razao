"use client";

import Link from "next/link";
import { useState } from "react";
import { importDocuments, type ImportReport } from "./actions";
import { FailureAlert, Form, SubmitButton, useAction } from "@/components/form";
import { Badge, Card, Field, FileInput, Table, type BadgeTone } from "@/components/ui";
import { count, money } from "@/lib/format";
import { documentModel, OPERATION } from "@/lib/labels";

const MAX_BYTES = 20 * 1024 * 1024;

const OUTCOMES: Record<ImportReport["files"][number]["outcome"], { label: string; tone: BadgeTone }> = {
  REGISTERED: { label: "Registrada", tone: "positive" },
  CANCELLED: { label: "Cancelamento aplicado", tone: "info" },
  DUPLICATE: { label: "Já estava aqui", tone: "neutral" },
  REFUSED: { label: "Não entrou", tone: "danger" },
};

export function ImportForm({ companyId, taxId }: { companyId: string; taxId: string }) {
  const { state, action, pending } = useAction(importDocuments.bind(null, companyId));
  const [size, setSize] = useState(0);
  const tooLarge = size > MAX_BYTES;
  const report = !pending && state?.ok ? state.data : undefined;

  return (
    <div className="space-y-6">
      <Card>
        <Form action={action} className="space-y-4">
          <Field
            label="Arquivos"
            hint={`XML ou ZIP, até 20 MB por envio. A nota tem de ser de ou para o CNPJ ${taxId}`}
            error={tooLarge ? "Os arquivos somam mais de 20 MB. Mande em partes." : undefined}
          >
            <FileInput
              name="files"
              multiple
              required
              accept=".xml,.zip,text/xml,application/xml,application/zip"
              onChange={(event) => setSize([...(event.target.files ?? [])].reduce((total, file) => total + file.size, 0))}
            />
          </Field>
          {!pending && state && !state.ok && <FailureAlert failure={state} />}
          <SubmitButton pendingLabel="Conferindo as notas…" disabled={tooLarge}>
            Importar notas
          </SubmitButton>
        </Form>
      </Card>
      {report && <Report companyId={companyId} report={report} />}
    </div>
  );
}

function Report({ companyId, report }: { companyId: string; report: ImportReport }) {
  const summary = [
    count(report.registered, "nota registrada", "notas registradas"),
    report.cancelled > 0 && count(report.cancelled, "cancelamento", "cancelamentos"),
    report.duplicates > 0 && count(report.duplicates, "repetida", "repetidas"),
    report.refused > 0 && `${report.refused} de fora`,
  ].filter(Boolean);
  // O que não entrou vem primeiro: é o que ainda pede trabalho.
  const files = [...report.files].sort((a, b) => Number(b.outcome === "REFUSED") - Number(a.outcome === "REFUSED"));
  return (
    <section className="space-y-3">
      <h3 role="status" className="text-sm font-semibold">
        {summary.join(", ")}
      </h3>
      <Table>
        <thead>
          <tr>
            <th>Arquivo</th>
            <th>Resultado</th>
            <th>Nota</th>
            <th className="text-right">Valor</th>
          </tr>
        </thead>
        <tbody>
          {files.map((file, index) => (
            <tr key={`${file.file}/${index}`} className="align-top">
              <td className="max-w-[32ch] font-mono text-xs break-all">{file.file}</td>
              <td>
                <Badge tone={OUTCOMES[file.outcome].tone}>{OUTCOMES[file.outcome].label}</Badge>
                {file.detail && (
                  <p className="mt-1 max-w-[60ch] text-sm">
                    {file.detail} {file.code && <span className="font-mono text-xs text-muted">{file.code}</span>}
                  </p>
                )}
              </td>
              <td className="whitespace-nowrap">
                {file.document && (
                  <>
                    <Link href={`/empresas/${companyId}/documentos/${file.document.id}`} className="font-medium text-link underline-offset-4 hover:underline">
                      {documentModel(file.document.model)} {file.document.number}
                    </Link>
                    <span className="block text-xs text-muted">{OPERATION[file.document.type].label}</span>
                  </>
                )}
              </td>
              <td className="tabular text-right">{file.document && money(file.document.totalAmount)}</td>
            </tr>
          ))}
        </tbody>
      </Table>
    </section>
  );
}
