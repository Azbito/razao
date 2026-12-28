import Link from "next/link";
import { cx } from "@/components/ui";

const kinds = [
  { path: "notas", label: "NF-e, mercadorias" },
  { path: "notas/servicos", label: "NFS-e, serviços" },
] as const;

/** Troca entre as duas listas de notas emitidas, no mesmo mês. */
export function KindLinks({ companyId, current, period }: { companyId: string; current: (typeof kinds)[number]["path"]; period: string }) {
  return (
    <nav aria-label="Tipo de nota" className="flex w-fit gap-1 rounded-full bg-well p-1 text-sm">
      {kinds.map(({ path, label }) => (
        <Link
          key={path}
          href={`/empresas/${companyId}/${path}?period=${period}`}
          aria-current={path === current ? "page" : undefined}
          className={cx("rounded-full px-3.5 py-1.5 transition-colors duration-200", path === current ? "bg-raised font-semibold text-ink" : "text-muted hover:text-ink")}
        >
          {label}
        </Link>
      ))}
    </nav>
  );
}
