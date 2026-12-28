import type { Metadata } from "next";
import { connection } from "next/server";
import { Suspense } from "react";
import { CircleAlert } from "lucide-react";
import { signInWithKeycloak } from "../session-actions";
import { BrandMark } from "@/components/brand-mark";
import { ThemePicker } from "@/components/theme-picker";
import { safePath } from "@/lib/return-to";
import { InvoiceJourney } from "./invoice-journey";
import { DemoAccess } from "./demo-access";
import { SignInButton } from "./sign-in-button";

export const metadata: Metadata = { title: "Entrar" };

export default function Login({ searchParams }: PageProps<"/login">) {
  return (
    <div className="min-h-dvh p-2 sm:p-4">
      <div className="mx-auto flex min-h-[calc(100dvh-1rem)] max-w-[88rem] flex-col rounded-[var(--radius-frame)] border border-line bg-frame sm:min-h-[calc(100dvh-2rem)]">
        <header className="flex items-center justify-between px-5 pt-5 sm:px-8 sm:pt-7">
          <div className="flex items-center gap-3">
            <BrandMark className="size-9" />
            <span className="text-lg font-semibold tracking-[-0.01em]">Razão</span>
          </div>
          <div className="flex items-center gap-5">
            <span className="hidden text-sm text-muted md:inline">Contabilidade para escritórios</span>
            <ThemePicker />
          </div>
        </header>

        <main className="grid flex-1 items-center gap-6 px-3 pt-5 pb-3 sm:px-6 sm:pb-6 lg:grid-cols-[minmax(0,1.45fr)_minmax(22rem,1fr)] lg:gap-10 lg:px-8 lg:pb-8">
          {/* Entrar vem primeiro no DOM (leitores de tela, teclado e mobile); no desktop fica à direita. */}
          <section
            aria-labelledby="sign-in-title"
            className="contrast-panel flex flex-col gap-7 rounded-[var(--radius-panel)] bg-contrast p-6 text-contrast-ink sm:p-8 lg:col-start-2 lg:row-start-1 lg:self-center"
          >
            <div>
              <h2 id="sign-in-title" className="text-[1.75rem] leading-tight font-normal tracking-[-0.025em]">
                Entrar no escritório
              </h2>
              <p className="mt-2 text-sm leading-relaxed text-contrast-muted">
                Use a conta do seu escritório. A senha é digitada no Keycloak, o login único do Razão; esta página nunca a vê.
              </p>

              <Suspense fallback={<SignInButton disabled />}>
                <SignInForm searchParams={searchParams} />
              </Suspense>
            </div>

            <Suspense>
              <LocalDemoAccess />
            </Suspense>
          </section>

          <div className="space-y-7 px-2 lg:col-start-1 lg:row-start-1 lg:px-0">
            <div className="max-w-xl">
              <h1 className="text-[2.25rem] leading-[1.08] font-light tracking-[-0.035em] text-balance sm:text-[3.25rem]">
                Da nota fiscal à apuração, sem digitar duas vezes.
              </h1>
              <p className="mt-4 max-w-[52ch] text-base leading-relaxed text-muted">
                CBS e IBS calculados pela calculadora oficial da Receita, lançamentos por partidas dobradas e apuração mensal de
                todas as empresas do escritório.
              </p>
            </div>
            <InvoiceJourney />
          </div>
        </main>
      </div>
    </div>
  );
}

/** Códigos que o Auth.js devolve em ?error= quando o login não fecha. */
const ERRORS: Record<string, string> = {
  Configuration:
    process.env.NODE_ENV === "development"
      ? "O Keycloak não respondeu. Confira se ele está no ar (docker compose up) e tente de novo."
      : "O login do escritório não respondeu. Tente de novo em instantes; se continuar, fale com o administrador do escritório.",
  AccessDenied: "O Keycloak recusou o acesso desta conta ao Razão.",
  Verification: "O link de login expirou. Entre de novo.",
};

/** As contas de exemplo só existem no realm local. O endereço é lido a cada pedido: na imagem pronta, o build não o conhece. */
async function LocalDemoAccess() {
  await connection();
  const local = process.env.AUTH_KEYCLOAK_ISSUER?.startsWith("http://localhost");
  return local || process.env.RAZAO_DEMO_ACCESS === "true" ? <DemoAccess /> : null;
}

async function SignInForm({ searchParams }: { searchParams: PageProps<"/login">["searchParams"] }) {
  const { returnTo, error } = await searchParams;
  const message = typeof error === "string" ? (ERRORS[error] ?? "Não foi possível concluir o login. Tente de novo.") : null;
  return (
    <form action={signInWithKeycloak} className="mt-7 space-y-3">
      {message && (
        <p role="alert" className="flex gap-2.5 rounded-2xl bg-contrast-danger-soft px-4 py-3 text-sm text-contrast-danger">
          <CircleAlert aria-hidden="true" strokeWidth={1.75} className="mt-0.5 size-4 shrink-0" />
          {message}
        </p>
      )}
      <input type="hidden" name="returnTo" value={safePath(returnTo)} />
      <SignInButton />
    </form>
  );
}
