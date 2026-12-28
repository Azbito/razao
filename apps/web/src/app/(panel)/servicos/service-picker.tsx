import Link from "next/link";
import { api, load, type Schemas } from "@/lib/api/client";
import { currentListView } from "@/lib/current-list-view";
import { formatServiceCode } from "@/lib/format";
import { ISS_DUE_AT } from "@/lib/labels";
import { RecordList, type Column } from "@/components/record-list";
import { Button, EmptyState, Field, Input } from "@/components/ui";
import { ViewPicker } from "@/components/view-picker";

const columns = (path: string): Column<Schemas["ServiceCatalogServiceView"]>[] => [
  {
    label: "Código",
    slot: "title",
    mono: true,
    className: "align-top",
    cell: ({ code, name, supported }) =>
      supported ? (
        <Link href={`${path}?code=${code}`} className="font-semibold text-link underline-offset-4 hover:underline" aria-label={`Escolher ${formatServiceCode(code)}, ${name}`}>
          {formatServiceCode(code)}
        </Link>
      ) : (
        formatServiceCode(code)
      ),
  },
  {
    label: "Serviço",
    slot: "lead",
    className: "max-w-[75ch]",
    cell: ({ name, supported }) => (
      <>
        {name}
        {!supported && <span className="block text-xs text-muted">Pede dados de obra ou evento</span>}
      </>
    ),
  },
  { label: "ISS devido no", className: "align-top whitespace-nowrap max-sm:hidden", cell: ({ taxedAt }) => ISS_DUE_AT[taxedAt] },
];

/** Escolha do serviço na lista nacional. `path` é a tela que recebe o código escolhido, em ?code=. */
export async function ServicePicker({ path, search }: { path: string; search: string }) {
  const [view, client] = await Promise.all([currentListView(), api()]);
  const services = search ? load(await client.GET("/api/service-catalog", { params: { query: { search } } })) : [];
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-end gap-4">
        <form key={search} className="flex flex-wrap items-end gap-2">
          <Field label="Serviço da lista nacional" className="w-full sm:w-96">
            <Input type="search" name="search" required defaultValue={search} maxLength={60} placeholder="contabilidade, limpeza ou 17.19" autoComplete="off" autoFocus={!search} />
          </Field>
          <Button type="submit" variant={search ? "secondary" : "primary"}>
            Buscar serviço
          </Button>
        </form>
        {services.length > 0 && <ViewPicker view={view} />}
      </div>
      {search && services.length === 0 && (
        <EmptyState>
          Nenhum serviço da lista nacional com “{search}”. Tente uma palavra só, como “manutenção”, ou o número do item da lei, como 14.01.
        </EmptyState>
      )}
      {services.length > 0 && <RecordList view={view} items={services} itemKey={({ code }) => code} columns={columns(path)} />}
      {services.some((service) => !service.supported) && (
        <p className="max-w-[75ch] text-xs text-muted">O Razão ainda não emite nota de obra nem de evento. Emita essas pelo portal nacional e importe o XML em Documentos.</p>
      )}
    </div>
  );
}
