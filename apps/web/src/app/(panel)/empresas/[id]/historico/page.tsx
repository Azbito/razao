import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, load, type Schemas } from "@/lib/api/client";
import { auditUser, OPERATIONS, readChanges, RECORDS, recordHref } from "@/lib/audit";
import { formatDateTime } from "@/lib/format";
import { queryText } from "@/lib/period";
import { EmptyState, LinkButton, Loading, SectionTitle } from "@/components/ui";

export const metadata: Metadata = { title: "Histórico" };

export default function AuditTrail(props: PageProps<"/empresas/[id]/historico">) {
  return (
    <div className="space-y-6">
      <SectionTitle subtitle="Tudo o que mudou nesta empresa, por quem e quando. O registro é feito pelo banco de dados e não pode ser editado.">Histórico de alterações</SectionTitle>
      <Suspense fallback={<Loading rows={6} />}>
        <Content {...props} />
      </Suspense>
    </div>
  );
}

const UUID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;

async function Content({ params, searchParams }: PageProps<"/empresas/[id]/historico">) {
  const [{ id }, query, client] = await Promise.all([params, searchParams, api()]);
  const recordId = UUID.test(queryText(query, "recordId")) ? queryText(query, "recordId") : undefined;
  const before = Number(queryText(query, "before")) || undefined;
  const page = load(await client.GET("/api/companies/{companyId}/audit", { params: { path: { companyId: id }, query: { recordId, before } } }));
  const older = new URLSearchParams({ ...(recordId ? { recordId } : {}), before: String(page.next ?? "") });

  return (
    <div className="space-y-4">
      {recordId && (
        <p className="text-sm text-muted">
          Só um registro.{" "}
          <Link href={`/empresas/${id}/historico`} className="text-link underline-offset-4 hover:underline">
            Ver a empresa toda
          </Link>
        </p>
      )}
      {page.items.length === 0 ? (
        <EmptyState>Nenhuma alteração{before ? " mais antiga" : recordId ? " neste registro" : " ainda"}.</EmptyState>
      ) : (
        <ol className="divide-y divide-line rounded-card border border-line bg-surface text-sm">
          {page.items.map((entry) => (
            <EntryRow key={entry.id} companyId={id} entry={entry} />
          ))}
        </ol>
      )}
      <div className="flex justify-between gap-3">
        {before ? (
          <LinkButton href={`/empresas/${id}/historico${recordId ? `?recordId=${recordId}` : ""}`} variant="secondary">
            Voltar às mais recentes
          </LinkButton>
        ) : (
          <span />
        )}
        {page.next && (
          <LinkButton href={`?${older}`} variant="secondary">
            Ver mais antigas
          </LinkButton>
        )}
      </div>
    </div>
  );
}

function EntryRow({ companyId, entry }: { companyId: string; entry: Schemas["AuditEntry"] }) {
  const href = entry.operation === "DELETE" ? null : recordHref(companyId, entry.record, entry.recordId);
  const record = RECORDS[entry.record] ?? entry.record;
  const changes = readChanges(entry.changes);
  return (
    <li className="grid gap-x-6 gap-y-1 px-5 py-3 sm:grid-cols-[9rem_minmax(0,1fr)]">
      <p className="tabular text-muted">{formatDateTime(entry.at)}</p>
      <div className="min-w-0 space-y-1.5">
        <p>
          {OPERATIONS[entry.operation] ?? entry.operation}{" "}
          {href ? (
            <Link href={href} className="text-link underline underline-offset-4">
              {record}
            </Link>
          ) : (
            record
          )}
          <span className="text-muted"> · {auditUser(entry.userName)}</span>
        </p>
        {changes.length > 0 && (
          <ul className="space-y-1">
            {changes.map((change) => (
              <li key={change.field} className="break-words">
                <span className="text-muted">{change.field}:</span> {change.before && <>{change.before} <span className="text-muted">para</span> </>}
                {change.after}
              </li>
            ))}
          </ul>
        )}
      </div>
    </li>
  );
}
