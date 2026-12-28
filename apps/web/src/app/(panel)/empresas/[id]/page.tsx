import { redirect } from "next/navigation";
import { getCompany } from "@/lib/company";
import { AREAS } from "@/lib/permissions";
import { currentUser } from "@/lib/session";
import { companyTabs } from "./company-tabs";

export default async function Company({ params }: PageProps<"/empresas/[id]">) {
  const { id } = await params;
  const [company, user] = await Promise.all([getCompany(id), currentUser()]);
  const areas = AREAS.map(({ area }) => area).filter((area) => user?.reads(area));
  const [first] = companyTabs(company.regime, areas);
  redirect(first ? `/empresas/${id}/${first.path}` : "/sem-acesso");
}
