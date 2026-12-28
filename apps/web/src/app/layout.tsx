import type { Metadata } from "next";
import "@fontsource-variable/manrope";
import { themeScript } from "@/lib/theme";
import "./globals.css";

export const metadata: Metadata = {
  title: { default: "Razão", template: "%s · Razão" },
  description: "Contabilidade e emissão de NF-e para escritórios contábeis, com a calculadora de tributos da Receita.",
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    // O script do tema muda o data-theme antes de o React assumir a página.
    <html lang="pt-BR" suppressHydrationWarning>
      <head>
        <script dangerouslySetInnerHTML={{ __html: themeScript }} />
      </head>
      <body className="min-h-dvh">{children}</body>
    </html>
  );
}
