"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { cx } from "@/components/ui";
import type { Area } from "@/lib/permissions";
import { companyTabs } from "./company-tabs";

export function CompanyTabs({ companyId, simplified, areas }: { companyId: string; simplified: boolean; areas: Area[] }) {
  const pathname = usePathname();
  const regime = simplified ? "SIMPLIFIED" : "REGULAR";
  return (
    <nav aria-label="Empresa" className="-mb-px flex gap-5 overflow-x-auto border-b border-line text-sm">
      {companyTabs(regime, areas)
        .map((tab) => {
          const href = `/empresas/${companyId}/${tab.path}`;
          const active = pathname === href || pathname.startsWith(`${href}/`);
          return (
            <Link
              key={tab.path}
              href={href}
              aria-current={active ? "page" : undefined}
              className={cx(
                "border-b-2 pb-2.5 whitespace-nowrap transition-colors",
                active ? "border-link font-medium text-ink" : "border-transparent text-muted hover:text-ink",
              )}
            >
              {tab.label}
            </Link>
          );
        })}
    </nav>
  );
}
