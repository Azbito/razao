import { defineConfig, devices } from "@playwright/test";

/**
 * Navegador de verdade contra o sistema inteiro no ar, com a SEFAZ simulada:
 *   RAZAO_CLOCK_OFFSET=P120D docker compose --profile web up -d --build --wait web
 *   pnpm --filter web e2e
 * O relógio vai adiantado porque os testes passam pela confirmação de crédito, que só existe a partir
 * de março de 2027, quando a cobrança começa.
 */
export default defineConfig({
  testDir: "./e2e",
  timeout: 60_000,
  expect: { timeout: 15_000 },
  forbidOnly: Boolean(process.env.CI),
  reporter: "list",
  use: { ...devices["Desktop Chrome"], baseURL: process.env.E2E_WEB ?? "http://localhost:3000", locale: "pt-BR", timezoneId: "America/Sao_Paulo", trace: "retain-on-failure" },
  projects: [
    { name: "sign-in", testMatch: "sign-in.setup.ts" },
    { name: "flow", testMatch: "flow.spec.ts", dependencies: ["sign-in"] },
    { name: "appearance", testMatch: "appearance.spec.ts", dependencies: ["flow"], fullyParallel: true },
  ],
});
