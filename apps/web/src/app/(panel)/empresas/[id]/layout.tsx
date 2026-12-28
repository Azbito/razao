import Image from "next/image";
import { Suspense } from "react";
import { formatTaxId } from "@/lib/format";
import { REGIME } from "@/lib/labels";
import { getCompany, getLogoUrl } from "@/lib/company";
import { AREAS } from "@/lib/permissions";
import { currentUser } from "@/lib/session";
import { BackLink, Badge } from "@/components/ui";
import { CompanyTabs } from "./tabs";

export default function CompanyLayout({ children, params }: LayoutProps<"/empresas/[id]">) {
  return (
    <div className="space-y-6">
      <div className="space-y-4">
        <BackLink href="/empresas">Empresas</BackLink>
        <Suspense fallback={<div className="h-12 w-80 max-w-full animate-pulse rounded-field bg-raised" />}>
          <Header params={params} />
        </Suspense>
      </div>
      {children}
    </div>
  );
}

async function Header({ params }: { params: LayoutProps<"/empresas/[id]">["params"] }) {
  const { id } = await params;
  const [company, user] = await Promise.all([getCompany(id), currentUser()]);
  const areas = AREAS.map(({ area }) => area).filter((area) => user?.reads(area));
  const logoUrl = company.hasLogo ? await getLogoUrl(id) : null;
  return (
    <>
      <div className="flex flex-wrap items-center gap-3">
        {logoUrl && (
          <Image src={logoUrl} alt="" width={40} height={40} unoptimized className="size-10 rounded-xl border border-line bg-white bg-clip-padding object-contain" />
        )}
        <h1 className="min-w-0 text-2xl tracking-[-0.025em] break-words">{company.legalName}</h1>
        <Badge tone={REGIME[company.regime].tone}>{REGIME[company.regime].label}</Badge>
      </div>
      <p className="font-mono text-xs text-muted">
        {formatTaxId(company.taxId)} · {company.state}
      </p>
      <CompanyTabs companyId={id} simplified={company.regime === "SIMPLIFIED"} areas={areas} />
    </>
  );
}
