"use client";

import { useState } from "react";
import { Button } from "./ui";

/** Copia um texto que está à vista. Sem permissão da área de transferência, dá para copiar à mão. */
export function CopyButton({ text, children }: { text: string; children: string }) {
  const [copied, setCopied] = useState(false);

  async function copy() {
    try {
      await navigator.clipboard.writeText(text);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1600);
    } catch {
      setCopied(false);
    }
  }

  return (
    <Button type="button" variant="secondary" onClick={copy}>
      <span aria-live="polite">{copied ? "Copiado" : children}</span>
    </Button>
  );
}
