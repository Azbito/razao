import { LinkButton } from "./ui";
import type { Query } from "@/lib/period";

/** Anterior e próxima, mantendo os filtros da URL. Some quando tudo cabe numa página. */
export function Pagination({ page, size, total, query }: { page: number; size: number; total: number; query: Query }) {
  const pages = Math.ceil(total / size);
  if (pages <= 1) return null;
  const href = (target: number) => {
    const params = new URLSearchParams();
    for (const [name, value] of Object.entries(query)) {
      if (typeof value === "string" && value !== "") params.set(name, value);
    }
    params.set("page", String(target + 1));
    return `?${params}`;
  };
  return (
    <nav aria-label="Páginas" className="flex flex-wrap items-center justify-between gap-3 text-sm text-muted">
      <p className="tabular">
        {page * size + 1} a {Math.min(total, (page + 1) * size)} de {total}
      </p>
      <div className="flex gap-2">
        {page > 0 && (
          <LinkButton href={href(page - 1)} variant="secondary">
            Página anterior
          </LinkButton>
        )}
        {page + 1 < pages && (
          <LinkButton href={href(page + 1)} variant="secondary">
            Próxima página
          </LinkButton>
        )}
      </div>
    </nav>
  );
}
