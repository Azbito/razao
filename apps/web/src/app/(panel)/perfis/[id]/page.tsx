import type { Metadata } from "next";
import { Suspense } from "react";
import { api, load } from "@/lib/api/client";
import { currentUser } from "@/lib/session";
import { BackLink, Loading, PageTitle } from "@/components/ui";
import { ProfileForm } from "../profile-form";

export const metadata: Metadata = { title: "Perfil de emissão" };

export default function EditProfile(props: PageProps<"/perfis/[id]">) {
  return (
    <div className="space-y-6">
      <BackLink href="/perfis">Perfis de emissão</BackLink>
      <Suspense fallback={<Loading rows={6} />}>
        <Content {...props} />
      </Suspense>
    </div>
  );
}

async function Content({ params }: PageProps<"/perfis/[id]">) {
  const [{ id }, user, client] = await Promise.all([params, currentUser(), api()]);
  const profile = load(await client.GET("/api/invoice-profiles/{id}", { params: { path: { id } } }));
  return (
    <>
      <PageTitle subtitle="A mudança vale para as próximas notas. As já emitidas não mudam.">{profile.name}</PageTitle>
      <ProfileForm id={id} current={profile} readOnly={!user?.writes("INVOICING")} />
    </>
  );
}
