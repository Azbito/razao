"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { Suspense } from "react";
import { cx } from "@/components/ui";

type Allowed = { invoicing?: boolean; administrator?: boolean };

/** Sem saber quem é (carregando), aparece só o que todo mundo tem. */
const itemsFor = ({ invoicing, administrator }: Allowed) => [
  { href: "/empresas", label: "Empresas" },
  ...(invoicing
    ? [
        { href: "/perfis", label: "Perfis de emissão" },
        { href: "/servicos", label: "Serviços" },
      ]
    : []),
  ...(administrator ? [{ href: "/equipe", label: "Equipe" }] : []),
];

export function Navigation(allowed: Allowed) {
  return (
    <Suspense fallback={<Links pathname="" {...allowed} />}>
      <CurrentLinks {...allowed} />
    </Suspense>
  );
}

/** usePathname é dado da requisição: fica atrás de Suspense para o shell continuar estático. */
function CurrentLinks(allowed: Allowed) {
  return <Links pathname={usePathname()} {...allowed} />;
}

function Links({ pathname, ...allowed }: Allowed & { pathname: string }) {
  return (
    <nav aria-label="Principal" className="flex gap-1 md:flex-col">
      {itemsFor(allowed).map((item) => {
        const active = pathname === item.href || pathname.startsWith(`${item.href}/`);
        return (
          <Link
            key={item.href}
            href={item.href}
            aria-current={active ? "page" : undefined}
            className={cx(
              "rounded-full px-3.5 py-2 text-sm transition-colors duration-200",
              active ? "bg-raised font-semibold text-ink" : "text-muted hover:bg-raised/60 hover:text-ink",
            )}
          >
            {item.label}
          </Link>
        );
      })}
    </nav>
  );
}
