import type { ReactNode } from "react";
import { Button, Field, Input } from "./ui";
import { Select } from "./select";
import { DateField } from "@/components/date-field";

type FilterOption = { value: string; label: string };

/** Formulário GET acima das listas do mês: mês, busca e as opções de cada lista. */
export function ListFilters({
  period,
  search,
  searchHint,
  children,
}: {
  period: string;
  search: string;
  searchHint: string;
  children?: ReactNode;
}) {
  return (
    // A key faz os campos acompanharem a URL quando ela muda por um link.
    <form key={`${period}/${search}`} className="flex flex-wrap items-end gap-2">
      <DateField kind="month" label="Mês" name="period" defaultValue={period} required className="w-40" />
      <Field label="Buscar" className="w-full sm:w-64">
        <Input type="search" name="search" defaultValue={search} maxLength={60} placeholder={searchHint} autoComplete="off" />
      </Field>
      {children}
      <Button type="submit" variant="secondary">
        Filtrar
      </Button>
    </form>
  );
}

export function FilterSelect({ label, name, value, all, options }: { label: string; name: string; value: string; all: string; options: FilterOption[] }) {
  return (
    <Field label={label}>
      <Select key={value} name={name} defaultValue={value}>
        <option value="">{all}</option>
        {options.map((option) => (
          <option key={option.value} value={option.value}>
            {option.label}
          </option>
        ))}
      </Select>
    </Field>
  );
}
