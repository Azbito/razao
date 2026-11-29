"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { Suspense } from "react";
import { cx } from "@/components/ui";

const itens = [
  { href: "/empresas", rotulo: "Empresas" },
  { href: "/perfis", rotulo: "Perfis de emissão" },
];

export function Navegacao() {
  return (
    <Suspense fallback={<Links caminho="" />}>
      <NavegacaoAtiva />
    </Suspense>
  );
}

/** usePathname é dado da requisição: fica atrás de Suspense para o shell continuar estático. */
function NavegacaoAtiva() {
  return <Links caminho={usePathname()} />;
}

function Links({ caminho }: { caminho: string }) {
  return (
    <nav className="flex gap-1 md:flex-col">
      {itens.map((item) => {
        const ativo = caminho === item.href || caminho.startsWith(`${item.href}/`);
        return (
          <Link
            key={item.href}
            href={item.href}
            aria-current={ativo ? "page" : undefined}
            className={cx(
              "rounded-md px-3 py-2 text-sm transition-colors",
              ativo ? "bg-white font-medium text-stone-900 shadow-xs ring-1 ring-stone-200" : "text-stone-600 hover:bg-white/60 hover:text-stone-900",
            )}
          >
            {item.rotulo}
          </Link>
        );
      })}
    </nav>
  );
}
