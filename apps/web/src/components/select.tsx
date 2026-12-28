"use client";

import { Combobox } from "@base-ui/react/combobox";
import { Select as Base } from "@base-ui/react/select";
import { Check, ChevronDown, Search } from "lucide-react";
import { Children, Fragment, isValidElement, type ReactNode } from "react";
import { cx, inputStyle } from "./ui";

export type SelectOption = { value: string; label: string; disabled?: boolean; group?: string };

/** A partir daqui a lista ganha um campo de busca. */
const SEARCH_FROM = 9;

const popupStyle =
  "z-50 w-max min-w-(--anchor-width) max-w-[min(32rem,calc(100vw-2rem))] overflow-hidden rounded-notice border border-line-strong bg-surface p-1 text-sm text-ink shadow-lg shadow-black/15 outline-none transition-[opacity,transform] duration-150 data-ending-style:opacity-0 data-starting-style:-translate-y-1 data-starting-style:opacity-0 motion-reduce:transition-none";
const listStyle = "max-h-[min(18rem,var(--available-height))] overflow-y-auto";
const itemStyle =
  "flex cursor-pointer items-start gap-2 rounded-field px-2 py-1.5 outline-none select-none data-disabled:opacity-50 data-highlighted:bg-raised data-selected:font-semibold";
const triggerStyle = cx(inputStyle, "flex cursor-pointer items-center justify-between gap-2 text-left");

type Props = {
  name?: string;
  value?: string;
  defaultValue?: string | number;
  onValueChange?: (value: string) => void;
  required?: boolean;
  className?: string;
  /** As mesmas <option> de um <select> nativo. */
  children?: ReactNode;
  options?: SelectOption[];
};

const text = (node: ReactNode) => Children.toArray(node).join("");

type OptionProps = { value?: string | number; disabled?: boolean; label?: string; children?: ReactNode };

function fromChildren(children: ReactNode, group?: string): SelectOption[] {
  return Children.toArray(children).flatMap((child) => {
    if (!isValidElement<OptionProps>(child)) return [];
    const { value, disabled, label, children: content } = child.props;
    if (child.type === "optgroup") return fromChildren(content, label);
    return [{ value: String(value ?? text(content)), label: text(content), disabled, group }];
  });
}

/** O nome do grupo vai em cima da primeira opção dele que está à vista. */
const heading = (option: SelectOption, previous?: SelectOption) =>
  option.group && option.group !== previous?.group ? (
    <span aria-hidden className="block px-2 pt-2 pb-1 text-xs font-medium text-muted">
      {option.group}
    </span>
  ) : null;

/** A lista já filtrada pela busca, para o título do grupo acompanhar o que sobrou. */
function Grouped() {
  const shown = Combobox.useFilteredItems<SelectOption>();
  return shown.map((option, index) => (
    <Fragment key={option.value}>
      {heading(option, shown[index - 1])}
      <Combobox.Item value={option} disabled={option.disabled} className={itemStyle}>
        <span className="mt-0.5 size-4 shrink-0">
          <Combobox.ItemIndicator>
            <Check aria-hidden className="size-4" />
          </Combobox.ItemIndicator>
        </span>
        <span>{option.label}</span>
      </Combobox.Item>
    </Fragment>
  ));
}

export function Select({ children, options, value, defaultValue, onValueChange, name, required, className }: Props) {
  const all = options ?? fromChildren(children);
  // A opção desabilitada e vazia é o "Escolha…": vira o texto de quando nada foi escolhido.
  const placeholder = all.find((option) => option.disabled && option.value === "");
  const items = all.filter((option) => option !== placeholder);
  const initial = defaultValue === undefined ? (placeholder ? null : (items[0]?.value ?? null)) : String(defaultValue) || (placeholder ? null : "");
  const trigger = cx(triggerStyle, className);
  const icon = <ChevronDown aria-hidden className="size-4 shrink-0 text-muted" />;
  const check = <Check aria-hidden className="size-4" />;

  if (items.length < SEARCH_FROM) {
    return (
      <Base.Root
        items={items}
        name={name}
        required={required}
        value={value}
        defaultValue={value === undefined ? initial : undefined}
        onValueChange={(next) => next !== null && onValueChange?.(next)}
      >
        <Base.Trigger className={trigger}>
          <Base.Value className="min-w-0 truncate" placeholder={placeholder?.label} />
          <Base.Icon>{icon}</Base.Icon>
        </Base.Trigger>
        <Base.Portal>
          <Base.Positioner sideOffset={6} alignItemWithTrigger={false} className="z-50">
            <Base.Popup className={popupStyle}>
              <Base.List className={listStyle}>
                {items.map((option, index) => (
                  <Fragment key={option.value}>
                    {heading(option, items[index - 1])}
                    <Base.Item value={option.value} disabled={option.disabled} className={itemStyle}>
                      <span className="mt-0.5 size-4 shrink-0">
                        <Base.ItemIndicator>{check}</Base.ItemIndicator>
                      </span>
                      <Base.ItemText>{option.label}</Base.ItemText>
                    </Base.Item>
                  </Fragment>
                ))}
              </Base.List>
            </Base.Popup>
          </Base.Positioner>
        </Base.Portal>
      </Base.Root>
    );
  }

  const byValue = (wanted: string | null) => items.find((option) => option.value === wanted) ?? null;
  return (
    <Combobox.Root
      items={items}
      name={name}
      required={required}
      value={value === undefined ? undefined : byValue(value)}
      defaultValue={value === undefined ? byValue(initial) : undefined}
      onValueChange={(next: SelectOption | null) => next && onValueChange?.(next.value)}
    >
      <Combobox.Trigger className={trigger}>
        <span className="min-w-0 truncate">
          <Combobox.Value placeholder={placeholder?.label} />
        </span>
        {icon}
      </Combobox.Trigger>
      <Combobox.Portal>
        <Combobox.Positioner sideOffset={6} align="start" className="z-50">
          <Combobox.Popup className={popupStyle}>
            <div className="flex items-center gap-2 border-b border-line px-2 pb-1">
              <Search aria-hidden className="size-4 shrink-0 text-muted" />
              <Combobox.Input aria-label="Buscar na lista" placeholder="Buscar" className="w-full bg-transparent py-1.5 outline-none placeholder:text-faint" />
            </div>
            <Combobox.Empty className="px-3 py-2 text-muted empty:hidden">Nada encontrado.</Combobox.Empty>
            <Combobox.List className={cx(listStyle, "mt-1")}>
              <Grouped />
            </Combobox.List>
          </Combobox.Popup>
        </Combobox.Positioner>
      </Combobox.Portal>
    </Combobox.Root>
  );
}
