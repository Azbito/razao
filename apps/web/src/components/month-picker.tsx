import Link from "next/link";
import { monthLabel } from "@/lib/format";
import { shiftMonth } from "@/lib/period";
import { Button } from "./ui";
import { DateField } from "@/components/date-field";

/** Formulário GET: muda o ?period= da URL. */
export function MonthPicker({ value }: { value: string }) {
  const neighbors = [shiftMonth(value, -1), shiftMonth(value, 1)];
  return (
    <div className="flex flex-wrap items-end gap-x-6 gap-y-3">
      {/* A key faz o campo acompanhar a URL quando o mês muda por um atalho. */}
      <form key={value} className="flex items-end gap-2">
        <DateField kind="month" label="Mês" name="period" defaultValue={value} required className="w-40" />
        <Button type="submit" variant="secondary">
          Ver mês
        </Button>
      </form>
      <nav aria-label="Meses vizinhos" className="flex gap-4 pb-2 text-sm">
        {neighbors.map((month) => (
          <Link key={month} href={`?period=${month}`} className="text-link underline-offset-4 hover:underline">
            {monthLabel(month)}
          </Link>
        ))}
      </nav>
    </div>
  );
}
