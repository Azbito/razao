import type { Metadata } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: { default: "Razão", template: "%s · Razão" },
  description: "Contabilidade e emissão de NF-e para escritórios contábeis, com a calculadora de tributos da Receita.",
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="pt-BR">
      <body className="min-h-dvh">{children}</body>
    </html>
  );
}
