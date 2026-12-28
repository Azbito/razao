import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, load } from "@/lib/api/client";
import { queryText } from "@/lib/period";
import { Button, EmptyState, Field, Input, Loading, PageTitle, Table } from "@/components/ui";

export const metadata: Metadata = { title: "Códigos de erro" };

export default function ErrorCatalog(props: PageProps<"/erros">) {
  return (
    <div className="space-y-6">
      <PageTitle subtitle="O código aparece junto de cada mensagem de erro e não muda. Informe-o ao pedir suporte.">Códigos de erro</PageTitle>
      <Suspense fallback={<Loading rows={6} />}>
        <CatalogTable {...props} />
      </Suspense>
    </div>
  );
}

/** Os marcadores {0}, {1}… só têm valor na resposta de erro real. */
const withoutMarkers = (message: string) => message.replace(/\{\d+\}/g, "…");

async function CatalogTable({ searchParams }: PageProps<"/erros">) {
  const [query, client] = await Promise.all([searchParams, api()]);
  const code = queryText(query, "code").toUpperCase();
  const catalog = load(await client.GET("/api/error-codes"));
  const entries = code ? catalog.filter((entry) => entry.code.startsWith(code)) : catalog;
  return (
    <div className="space-y-4">
      <form className="flex flex-wrap items-end gap-2">
        <Field label="Código">
          <Input name="code" key={code} defaultValue={code} className="font-mono" autoComplete="off" />
        </Field>
        <Button type="submit" variant="secondary">
          Buscar código
        </Button>
        {code && (
          <Link href="/erros" className="px-2 py-2 text-sm text-link underline-offset-4 hover:underline">
            Ver todos
          </Link>
        )}
      </form>
      {entries.length === 0 ? (
        <EmptyState>Nenhum código começa com {code}. Exemplo de código: EMI-004.</EmptyState>
      ) : (
        <Table>
          <thead>
            <tr>
              <th>Código</th>
              <th>Mensagem</th>
              <th className="text-right">HTTP</th>
            </tr>
          </thead>
          <tbody>
            {entries.map((entry) => (
              <tr key={entry.code}>
                <td className="font-mono text-xs whitespace-nowrap">{entry.code}</td>
                <td>{withoutMarkers(entry.message)}</td>
                <td className="tabular text-right text-muted">{entry.status}</td>
              </tr>
            ))}
          </tbody>
        </Table>
      )}
    </div>
  );
}
