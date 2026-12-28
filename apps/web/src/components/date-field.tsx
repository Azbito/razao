"use client";

import { Popover } from "@base-ui/react/popover";
import { CalendarDays, ChevronLeft, ChevronRight } from "lucide-react";
import { useEffect, useId, useRef, useState, type KeyboardEvent, type ReactNode, type RefObject } from "react";
import { addDays, addMonths, clamp, mask, monthGrid, placeholderFor, problem, toDisplay, toIso, type DateKind } from "@/lib/date-input";
import { cx, inputStyle } from "./ui";

type Props = {
  label: string;
  name: string;
  kind?: DateKind;
  /** No formato que o formulário envia: AAAA-MM-DD, AAAA-MM ou AAAA-MM-DDTHH:mm. */
  defaultValue?: string;
  min?: string;
  max?: string;
  required?: boolean;
  error?: string;
  hint?: ReactNode;
  className?: string;
};

/**
 * Data, mês ou data com hora: digita-se em pt-BR ou escolhe-se no calendário.
 * O que vai no envio é o campo escondido, em ISO, como nos campos nativos do navegador.
 */
export function DateField({ label, name, kind = "date", defaultValue = "", min, max, required, error, hint, className }: Props) {
  const id = useId();
  const [text, setText] = useState(() => toDisplay(kind, defaultValue));
  const [open, setOpen] = useState(false);
  const input = useRef<HTMLInputElement>(null);
  const focused = useRef<HTMLButtonElement>(null);
  const message = problem(kind, text, min, max);
  const value = message ? "" : (toIso(kind, text) ?? "");

  // O balão e o bloqueio do envio são os do navegador, como nos demais campos.
  useEffect(() => input.current?.setCustomValidity(message), [message]);

  function pick(picked: string) {
    if (kind !== "datetime") setText(toDisplay(kind, picked));
    else {
      // A hora da nota não se inventa: fica a digitada, ou o cursor para nela.
      const time = / (.*)$/.exec(text)?.[1] ?? "";
      setText(`${toDisplay("date", picked)} ${time}`);
    }
    setOpen(false);
  }

  const described = error || hint ? `${id}-note` : undefined;

  return (
    <div className={cx("group/field flex flex-col gap-1 text-sm", className)} data-invalid={error ? true : undefined}>
      <label htmlFor={id} className="font-medium text-ink">
        {label}
      </label>
      <div className="relative">
        <input
          ref={input}
          id={id}
          value={text}
          required={required}
          inputMode="numeric"
          autoComplete="off"
          placeholder={placeholderFor(kind)}
          aria-invalid={error ? true : undefined}
          aria-describedby={described}
          onChange={(event) => {
            const { value: typed, selectionStart } = event.target;
            // Corrigindo no meio do texto, reformatar jogaria o cursor para o fim.
            setText(selectionStart === typed.length ? mask(kind, typed) : typed);
          }}
          onBlur={() => setText((current) => (toIso(kind, current) ? mask(kind, current) : current))}
          onKeyDown={(event) => {
            if (event.altKey && event.key === "ArrowDown") {
              event.preventDefault();
              setOpen(true);
            }
          }}
          className={cx(inputStyle, "tabular pr-10")}
        />
        <input type="hidden" name={name} value={value} />
        <Popover.Root open={open} onOpenChange={setOpen}>
          <Popover.Trigger
            aria-label="Abrir calendário"
            className="absolute inset-y-1 right-1 flex aspect-square cursor-pointer items-center justify-center rounded-full text-muted hover:bg-raised hover:text-ink data-popup-open:bg-raised data-popup-open:text-ink"
          >
            <CalendarDays aria-hidden className="size-4" />
          </Popover.Trigger>
          <Popover.Portal>
            <Popover.Positioner sideOffset={8} align="end" className="z-50">
              <Popover.Popup
                initialFocus={focused}
                finalFocus={kind === "datetime" ? input : undefined}
                className="w-72 max-w-[calc(100vw-1rem)] rounded-notice border border-line-strong bg-surface p-3 text-sm text-ink shadow-lg shadow-black/15 outline-none transition-[opacity,transform] duration-150 data-ending-style:opacity-0 data-starting-style:-translate-y-1 data-starting-style:opacity-0 motion-reduce:transition-none"
              >
                <Popover.Title className="sr-only">{label}</Popover.Title>
                <Calendar
                  monthOnly={kind === "month"}
                  selected={value.slice(0, kind === "month" ? 7 : 10)}
                  min={min}
                  max={max}
                  focused={focused}
                  onPick={pick}
                  onClear={
                    required || text === ""
                      ? undefined
                      : () => {
                          setText("");
                          setOpen(false);
                        }
                  }
                />
              </Popover.Popup>
            </Popover.Positioner>
          </Popover.Portal>
        </Popover.Root>
      </div>
      {(error || hint) && (
        <span id={described} className={cx("text-xs", error ? "text-danger" : "text-muted")}>
          {error || hint}
        </span>
      )}
    </div>
  );
}

const WEEKDAYS = ["domingo", "segunda", "terça", "quarta", "quinta", "sexta", "sábado"];
const monthName = new Intl.DateTimeFormat("pt-BR", { month: "long", timeZone: "UTC" });
const shortMonth = new Intl.DateTimeFormat("pt-BR", { month: "short", timeZone: "UTC" });
const longDate = new Intl.DateTimeFormat("pt-BR", { dateStyle: "long", timeZone: "UTC" });
const localDate = new Intl.DateTimeFormat("en-CA", { timeZone: "America/Sao_Paulo" });
const asDate = (value: string) => new Date(`${value.length === 7 ? `${value}-01` : value}T00:00:00Z`);

const cellStyle =
  "tabular cursor-pointer rounded-full border border-transparent transition-colors duration-200 hover:bg-raised disabled:cursor-not-allowed disabled:opacity-35 disabled:hover:bg-transparent aria-[current=date]:border-line-strong aria-pressed:bg-accent aria-pressed:font-semibold aria-pressed:text-on-accent";
const navStyle =
  "flex size-8 shrink-0 cursor-pointer items-center justify-center rounded-full text-muted hover:bg-raised hover:text-ink disabled:cursor-not-allowed disabled:opacity-35 disabled:hover:bg-transparent";

type CalendarProps = {
  monthOnly: boolean;
  selected: string;
  min?: string;
  max?: string;
  focused: RefObject<HTMLButtonElement | null>;
  onPick: (value: string) => void;
  onClear?: () => void;
};

/** Só existe com o calendário aberto, então pode ler o relógio do navegador sem divergir do servidor. */
function Calendar({ monthOnly, selected, min, max, focused, onPick, onClear }: CalendarProps) {
  const today = localDate.format(new Date()).slice(0, monthOnly ? 7 : 10);
  const [cursor, setCursor] = useState(() => selected || clamp(today, min, max));
  const [choosingMonth, setChoosingMonth] = useState(monthOnly);
  const moveFocus = useRef(false);

  // O foco acompanha as setas do teclado; os botões de avançar continuam com o foco neles.
  useEffect(() => {
    if (moveFocus.current) focused.current?.focus();
    moveFocus.current = false;
  }, [cursor, choosingMonth, focused]);

  const month = cursor.slice(0, 7);
  const year = cursor.slice(0, 4);
  const outside = (value: string) => Boolean((min && value < min.slice(0, value.length)) || (max && value > max.slice(0, value.length)));

  function onKeyDown(event: KeyboardEvent) {
    const row = choosingMonth ? 3 : 7;
    const steps: Record<string, number> = { ArrowLeft: -1, ArrowRight: 1, ArrowUp: -row, ArrowDown: row };
    const pages: Record<string, number> = { PageUp: -1, PageDown: 1 };
    const step = steps[event.key];
    const page = pages[event.key];
    if (step === undefined && page === undefined) return;
    event.preventDefault();
    moveFocus.current = true;
    const next =
      step === undefined
        ? addMonths(cursor, choosingMonth ? page * 12 : page)
        : choosingMonth
          ? addMonths(cursor, step)
          : addDays(cursor, step);
    setCursor(clamp(next, min?.slice(0, next.length), max?.slice(0, next.length)));
  }

  const span = choosingMonth ? 12 : 1;
  const edge = choosingMonth ? `${year}-01` : month;
  const previousBlocked = Boolean(min && edge <= min.slice(0, 7));
  const nextBlocked = Boolean(max && (choosingMonth ? `${year}-12` : month) >= max.slice(0, 7));

  return (
    <div className="space-y-2">
      <div className="flex items-center justify-between gap-1">
        <button
          type="button"
          className={navStyle}
          aria-label={choosingMonth ? "Ano anterior" : "Mês anterior"}
          disabled={previousBlocked}
          onClick={() => setCursor(addMonths(cursor, -span))}
        >
          <ChevronLeft aria-hidden className="size-4" />
        </button>
        {monthOnly ? (
          <span aria-live="polite" className="font-semibold">
            {year}
          </span>
        ) : (
          <button
            type="button"
            aria-live="polite"
            className="cursor-pointer rounded-full px-3 py-1 font-semibold hover:bg-raised"
            onClick={() => setChoosingMonth(!choosingMonth)}
          >
            {choosingMonth ? year : `${monthName.format(asDate(month))} de ${year}`}
          </button>
        )}
        <button
          type="button"
          className={navStyle}
          aria-label={choosingMonth ? "Próximo ano" : "Próximo mês"}
          disabled={nextBlocked}
          onClick={() => setCursor(addMonths(cursor, span))}
        >
          <ChevronRight aria-hidden className="size-4" />
        </button>
      </div>

      {choosingMonth ? (
        <div className="grid grid-cols-3 gap-1" onKeyDown={onKeyDown}>
          {Array.from({ length: 12 }, (_, index) => {
            const option = `${year}-${String(index + 1).padStart(2, "0")}`;
            const current = option === month;
            return (
              <button
                key={option}
                ref={current ? focused : undefined}
                type="button"
                tabIndex={current ? 0 : -1}
                disabled={outside(option)}
                aria-label={`${monthName.format(asDate(option))} de ${year}`}
                aria-pressed={option === selected.slice(0, 7)}
                aria-current={option === today.slice(0, 7) ? "date" : undefined}
                className={cx(cellStyle, "py-2")}
                onClick={() => {
                  if (monthOnly) return onPick(option);
                  moveFocus.current = true;
                  setCursor(addMonths(cursor, index + 1 - Number(month.slice(5))));
                  setChoosingMonth(false);
                }}
              >
                {shortMonth.format(asDate(option)).replace(".", "")}
              </button>
            );
          })}
        </div>
      ) : (
        <div onKeyDown={onKeyDown}>
          <div aria-hidden className="grid grid-cols-7 text-center text-xs font-medium text-muted">
            {WEEKDAYS.map((day) => (
              <span key={day} className="py-1">
                {day.slice(0, 1).toUpperCase()}
              </span>
            ))}
          </div>
          {monthGrid(month).map((week) => (
            <div key={week[0]} className="grid grid-cols-7">
              {week.map((day) => (
                <button
                  key={day}
                  ref={day === cursor ? focused : undefined}
                  type="button"
                  tabIndex={day === cursor ? 0 : -1}
                  disabled={outside(day)}
                  aria-label={longDate.format(asDate(day))}
                  aria-pressed={day === selected}
                  aria-current={day === today ? "date" : undefined}
                  className={cx(cellStyle, "aspect-square", !day.startsWith(month) && "text-faint")}
                  onClick={() => onPick(day)}
                >
                  {Number(day.slice(8))}
                </button>
              ))}
            </div>
          ))}
        </div>
      )}

      <div className="flex justify-between gap-2 border-t border-line pt-2">
        <button
          type="button"
          disabled={outside(today)}
          onClick={() => onPick(today)}
          className="cursor-pointer rounded-full px-3 py-1 font-medium text-link hover:bg-raised disabled:cursor-not-allowed disabled:opacity-35"
        >
          {monthOnly ? "Este mês" : "Hoje"}
        </button>
        {onClear && (
          <button type="button" onClick={onClear} className="cursor-pointer rounded-full px-3 py-1 text-muted hover:bg-raised hover:text-ink">
            Limpar
          </button>
        )}
      </div>
    </div>
  );
}
