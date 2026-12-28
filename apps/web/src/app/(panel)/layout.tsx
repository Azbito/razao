import { Suspense } from "react";
import { signOutEverywhere } from "../session-actions";
import { currentUser } from "@/lib/session";
import { Navigation } from "./navigation";
import { PendingGate } from "./pending-gate";
import { BrandMark } from "@/components/brand-mark";
import { ThemePicker } from "@/components/theme-picker";
import { Badge, Loading } from "@/components/ui";

export default function PanelLayout({ children }: { children: React.ReactNode }) {
  return (
    <div className="md:grid md:min-h-dvh md:grid-cols-[15rem_minmax(0,1fr)]">
      <a
        href="#content"
        className="sr-only z-10 rounded-full bg-accent px-4 py-2 text-sm font-semibold text-on-accent focus:not-sr-only focus:absolute focus:top-3 focus:left-3"
      >
        Pular para o conteúdo
      </a>
      <aside className="flex flex-col gap-6 border-b border-line bg-frame p-4 md:border-r md:border-b-0">
        <div className="flex items-center gap-3 px-3 pt-1">
          <BrandMark className="size-8" />
          <span className="font-semibold tracking-[-0.01em]">Razão</span>
        </div>
        <Suspense fallback={<Navigation />}>
          <AllowedNavigation />
        </Suspense>
        <div className="mt-auto space-y-3">
          <ThemePicker className="w-full" />
          <Suspense fallback={<div className="h-14 animate-pulse rounded-notice bg-raised" />}>
            <UserMenu />
          </Suspense>
        </div>
      </aside>
      <main id="content" className="mx-auto w-full max-w-6xl p-6 md:p-10">
        <Suspense fallback={<Loading rows={6} />}>
          <PendingGate>{children}</PendingGate>
        </Suspense>
      </main>
    </div>
  );
}

async function AllowedNavigation() {
  const user = await currentUser();
  return <Navigation invoicing={user?.reads("INVOICING")} administrator={user?.administrator} />;
}

async function UserMenu() {
  const user = await currentUser();
  if (!user) return null;
  return (
    <div className="rounded-notice border border-line bg-surface p-3">
      <p className="truncate text-sm font-medium">{user.name}</p>
      <div className="mt-1 flex items-center justify-between">
        <Badge tone={user.pending ? "warning" : "positive"}>{user.role}</Badge>
        <form action={signOutEverywhere}>
          <button className="text-xs text-muted hover:text-ink">Sair</button>
        </form>
      </div>
    </div>
  );
}
