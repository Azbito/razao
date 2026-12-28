"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { cx } from "@/components/ui";

const abas = [
  { caminho: "notas", rotulo: "Notas fiscais" },
  { caminho: "emissao", rotulo: "Configuração de emissão" },
  { caminho: "documentos", rotulo: "Documentos" },
  { caminho: "lancamentos", rotulo: "Lançamentos" },
  { caminho: "balancete", rotulo: "Balancete" },
  { caminho: "apuracao", rotulo: "Apuração" },
];

export function Abas({ empresaId }: { empresaId: string }) {
  const caminho = usePathname();
  return (
    <nav className="-mb-px flex gap-5 overflow-x-auto border-b border-stone-200 text-sm">
      {abas.map((aba) => {
        const href = `/empresas/${empresaId}/${aba.caminho}`;
        const ativa = caminho.startsWith(href);
        return (
          <Link
            key={aba.caminho}
            href={href}
            aria-current={ativa ? "page" : undefined}
            className={cx(
              "whitespace-nowrap border-b-2 pb-2.5 transition-colors",
              ativa ? "border-emerald-700 font-medium text-stone-900" : "border-transparent text-stone-500 hover:text-stone-800",
            )}
          >
            {aba.rotulo}
          </Link>
        );
      })}
    </nav>
  );
}
