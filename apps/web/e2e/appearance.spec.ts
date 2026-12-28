import { readFile } from "node:fs/promises";
import AxeBuilder from "@axe-core/playwright";
import { expect, test, type Page } from "@playwright/test";
import { ACCOUNTANT, VISITED } from "./support";

/**
 * Cada tela nos dois temas, no computador e no celular: sem problema de acessibilidade que o axe
 * enxergue (contraste, rótulo, título) e sem rolagem lateral da página.
 * Com E2E_SCREENSHOTS=pasta, guarda também as imagens.
 */
test.use({ storageState: ACCOUNTANT });

const WIDTHS = { desktop: 1280, mobile: 390 };

function visitedPaths(value: Record<"seller" | "buyer" | "invoice" | "document" | "checked" | "provider" | "serviceInvoice" | "serviceDocument", string>) {
  return value;
}

async function screens(page: Page) {
  const visited = visitedPaths(JSON.parse(await readFile(VISITED, "utf8")));
  const company = `/empresas/${visited.seller}`;
  await page.goto("/perfis");
  const profile = await page.locator('main td a[href^="/perfis/"]').first().getAttribute("href");
  await page.goto("/servicos");
  const service = await page.locator('main td a[href^="/servicos/"]').first().getAttribute("href");
  return {
    companies: "/empresas",
    invoices: `${company}/notas`,
    invoice: visited.invoice,
    "new-invoice": `${company}/notas/nova`,
    "service-invoices": `/empresas/${visited.provider}/notas/servicos`,
    "service-invoice": visited.serviceInvoice,
    "new-service-invoice": `/empresas/${visited.provider}/notas/servicos/nova`,
    "service-document": visited.serviceDocument,
    documents: `${company}/documentos`,
    document: visited.document,
    "new-document": `${company}/documentos/novo`,
    import: `${company}/documentos/importar`,
    credits: `/empresas/${visited.buyer}/creditos`,
    "credits-empty": `${company}/creditos`,
    "tax-period": `${company}/apuracao`,
    "tax-authority": `/empresas/${visited.checked}/receita`,
    "tax-authority-empty": `${company}/receita`,
    entries: `${company}/lancamentos`,
    "new-entry": `${company}/lancamentos/novo`,
    "trial-balance": `${company}/balancete`,
    settings: `${company}/emissao`,
    registration: `${company}/cadastro`,
    audit: `${company}/historico`,
    profiles: "/perfis",
    profile: profile ?? "",
    services: "/servicos",
    service: service ?? "",
    "service-search": "/servicos/novo?search=manuten%C3%A7%C3%A3o",
    errors: "/erros",
    login: "/login",
    missing: "/empresas/00000000-0000-0000-0000-000000000000/notas",
  };
}

/** Abre a tela e devolve o que está errado nela. */
async function inspect(page: Page, name: string, path: string, shot: string) {
  await page.goto(path);
  await expect(page.locator("main .animate-pulse")).toHaveCount(0);
  const problems: string[] = [];
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
  if (overflow > 0) problems.push(`${name}: rola ${overflow}px para o lado`);
  // Texto que passa da borda do card não rola a página, então é medido à parte.
  const spilled = await page.locator("main ul > li").evaluateAll((items) => items.filter((item) => item.scrollWidth > item.clientWidth + 1).length);
  if (spilled > 0) problems.push(`${name}: texto fora da borda em ${spilled} card(s)`);
  const { violations } = await new AxeBuilder({ page }).analyze();
  for (const { id, nodes } of violations) {
    problems.push(`${name}: ${id} em ${nodes.slice(0, 3).map((node) => node.target.join(" ")).join(" | ")}`);
  }
  if (process.env.E2E_SCREENSHOTS) await page.screenshot({ path: `${process.env.E2E_SCREENSHOTS}/${shot}.png`, fullPage: true });
  return problems;
}

async function dress(page: Page, theme: "light" | "dark", width: number) {
  await page.addInitScript((value) => localStorage.setItem("razao-theme", value), theme);
  await page.emulateMedia({ reducedMotion: "reduce" });
  await page.setViewportSize({ width, height: 900 });
}

/** As listas que têm visão em cards. */
const LISTS = ["companies", "profiles", "services", "service-search", "invoices", "service-invoices", "documents", "credits"] as const;

for (const theme of ["light", "dark"] as const) {
  for (const [device, width] of Object.entries(WIDTHS)) {
    test(`tema ${theme}, ${device}`, async ({ page }) => {
      test.setTimeout(180_000);
      await dress(page, theme, width);
      const problems: string[] = [];
      for (const [name, path] of Object.entries(await screens(page))) problems.push(...(await inspect(page, name, path, `${name}-${theme}-${device}`)));
      expect(problems).toEqual([]);
    });

    test(`listas em cards, tema ${theme}, ${device}`, async ({ page, context, baseURL }) => {
      test.setTimeout(120_000);
      await dress(page, theme, width);
      const all = await screens(page);
      await context.addCookies([{ name: "razao-list-view", value: "cards", url: baseURL }]);
      const problems: string[] = [];
      for (const name of LISTS) {
        problems.push(...(await inspect(page, name, all[name], `${name}-cards-${theme}-${device}`)));
        if ((await page.locator("main ul > li").count()) === 0) problems.push(`${name}: nenhum card`);
      }
      expect(problems).toEqual([]);
    });
  }
}
