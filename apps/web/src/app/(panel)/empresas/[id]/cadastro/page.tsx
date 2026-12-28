import type { Metadata } from "next";
import { Suspense } from "react";
import { api, load } from "@/lib/api/client";
import { cityLabel } from "@/lib/cities";
import { getCompany } from "@/lib/company";
import { currentUser } from "@/lib/session";
import { Loading } from "@/components/ui";
import { CompanyForm } from "./company-form";

export const metadata: Metadata = { title: "Cadastro" };

export default function CompanyRegistration(props: PageProps<"/empresas/[id]/cadastro">) {
  return (
    <Suspense fallback={<Loading rows={4} />}>
      <Content {...props} />
    </Suspense>
  );
}

async function Content({ params }: PageProps<"/empresas/[id]/cadastro">) {
  const { id } = await params;
  const [company, user, client] = await Promise.all([getCompany(id), currentUser(), api()]);
  const cities = load(await client.GET("/api/cities", { params: { query: { search: String(company.cityCode) } } }));
  const city = cities.find(({ code }) => code === company.cityCode);
  return <CompanyForm company={company} city={city && cityLabel(city)} readOnly={!user?.writes("COMPANIES")} />;
}
