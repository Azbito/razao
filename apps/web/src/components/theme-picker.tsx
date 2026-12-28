"use client";

import { useId, useSyncExternalStore } from "react";
import { THEME_STORAGE_KEY, ThemePreference } from "@/lib/theme";
import { cx } from "./ui";

/* A opção marcada é pintada pelo data-theme do <html>, não pelo estado do React: já chega certa na primeira pintura. */
const options = [
  { value: ThemePreference.SYSTEM, label: "Sistema", selected: "theme-system:bg-raised-strong theme-system:text-ink" },
  { value: ThemePreference.LIGHT, label: "Claro", selected: "theme-light:bg-raised-strong theme-light:text-ink" },
  { value: ThemePreference.DARK, label: "Escuro", selected: "theme-dark:bg-raised-strong theme-dark:text-ink" },
];

const listeners = new Set<() => void>();

function parsePreference(value: string | null | undefined): ThemePreference {
  return value === ThemePreference.LIGHT || value === ThemePreference.DARK ? value : ThemePreference.SYSTEM;
}

function applyPreference(preference: ThemePreference) {
  if (preference === ThemePreference.SYSTEM) delete document.documentElement.dataset.theme;
  else document.documentElement.dataset.theme = preference;
  listeners.forEach((notify) => notify());
}

function savePreference(preference: ThemePreference) {
  try {
    if (preference === ThemePreference.SYSTEM) localStorage.removeItem(THEME_STORAGE_KEY);
    else localStorage.setItem(THEME_STORAGE_KEY, preference);
  } catch {
    // Navegador sem armazenamento: o tema vale até a página ser recarregada.
  }
  applyPreference(preference);
}

/** A escolha feita numa aba vale para as outras abertas. */
function onStorage(event: StorageEvent) {
  if (event.key === THEME_STORAGE_KEY || event.key === null) applyPreference(parsePreference(event.newValue));
}

function subscribe(notify: () => void) {
  if (listeners.size === 0) window.addEventListener("storage", onStorage);
  listeners.add(notify);
  return () => {
    listeners.delete(notify);
    if (listeners.size === 0) window.removeEventListener("storage", onStorage);
  };
}

const currentPreference = () => parsePreference(document.documentElement.dataset.theme);
const serverPreference = () => ThemePreference.SYSTEM;

export function ThemePicker({ className }: { className?: string }) {
  const name = useId();
  const preference = useSyncExternalStore(subscribe, currentPreference, serverPreference);
  return (
    <fieldset className={cx("flex w-fit rounded-full border border-line p-0.5 text-xs font-medium", className)}>
      <legend className="sr-only">Tema</legend>
      {options.map((option) => (
        <label
          key={option.value}
          className={cx(
            "relative flex-1 cursor-pointer rounded-full px-2.5 py-1 text-center text-muted transition-colors duration-200 hover:text-ink",
            "has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-focus",
            option.selected,
          )}
        >
          <input
            type="radio"
            name={name}
            value={option.value}
            checked={preference === option.value}
            onChange={() => savePreference(option.value)}
            className="absolute inset-0 cursor-pointer appearance-none rounded-full outline-none"
          />
          {option.label}
        </label>
      ))}
    </fieldset>
  );
}
