import Link from "next/link";
import { monthLabel } from "@/lib/format";
import { monthBounds, periodHref, shiftMonth, yearOf, type Period } from "@/lib/period";
import { Button, Field, Input } from "./ui";
import { DateField } from "@/components/date-field";

/** Formulário GET com ?from=&to=, mais atalhos para os meses vizinhos e o ano. */
export function PeriodPicker({ period, search }: { period: Period; search?: string }) {
  const previous = shiftMonth(period.from, -1);
  const next = shiftMonth(period.from, 1);
  const shortcuts = [
    { label: monthLabel(previous), period: monthBounds(previous) },
    { label: monthLabel(next), period: monthBounds(next) },
    { label: `ano de ${period.from.slice(0, 4)}`, period: yearOf(period.from) },
  ];
  return (
    <div className="space-y-3">
      {/* A key faz os campos acompanharem a URL quando o período muda por um atalho. */}
      <form key={`${period.from}/${period.to}/${search}`} className="flex flex-wrap items-end gap-2">
        <DateField label="De" name="from" defaultValue={period.from} required className="w-40" />
        <DateField label="Até" name="to" defaultValue={period.to} required className="w-40" />
        {search !== undefined && (
          <Field label="Histórico">
            <Input type="search" name="search" defaultValue={search} maxLength={60} autoComplete="off" />
          </Field>
        )}
        <Button type="submit" variant="secondary">
          Ver período
        </Button>
      </form>
      <nav aria-label="Atalhos de período" className="flex flex-wrap gap-x-4 gap-y-1 text-sm">
        {shortcuts.map((shortcut) => (
          <Link key={shortcut.label} href={periodHref(shortcut.period)} className="text-link underline-offset-4 hover:underline">
            {shortcut.label}
          </Link>
        ))}
      </nav>
    </div>
  );
}
