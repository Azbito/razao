import { randomInt } from "node:crypto";
import type { Locator, Page } from "@playwright/test";

export const ACCOUNTANT = "test-results/accountant.json";
export const AUDITOR = "test-results/auditor.json";
/** Endereços criados por flow.spec.ts, para appearance.spec.ts abrir as telas com dado dentro. */
export const VISITED = "test-results/visited.json";

function checkDigit(digits: string) {
  const sum = [...digits].reverse().reduce((total, digit, i) => total + Number(digit) * (2 + (i % 8)), 0);
  return sum % 11 < 2 ? 0 : 11 - (sum % 11);
}

/** CNPJ válido e novo, para uma execução não esbarrar na outra. */
export function randomTaxId() {
  const base = `${String(randomInt(1e8)).padStart(8, "0")}0001`;
  const first = checkDigit(base);
  return `${base}${first}${checkDigit(`${base}${first}`)}`;
}

/** Chave de acesso de uma NF-e de São Paulo, com o dígito verificador certo. */
export function invoiceKey(issuer: string, month: string, number: number) {
  const base = `35${month.slice(2, 4)}${month.slice(5, 7)}${issuer}55001${String(number).padStart(9, "0")}1${String(randomInt(1e8)).padStart(8, "0")}`;
  return `${base}${checkDigit(base)}`;
}

/** Cadastra uma empresa de Tatuí e devolve o id. */
export async function createCompany(page: Page, name: string, taxId = randomTaxId()) {
  await page.goto("/empresas");
  await page.getByRole("button", { name: "Nova empresa" }).click();
  await page.getByLabel("CNPJ").fill(taxId);
  await page.getByLabel("Razão social").fill(name);
  await page.getByLabel("Município").fill("Tatuí - SP");
  await page.getByRole("button", { name: "Cadastrar empresa" }).click();
  await page.waitForURL(/\/empresas\/[0-9a-f-]{36}\/emissao$/);
  return new URL(page.url()).pathname.split("/")[2];
}

/** Abre um campo de seleção e escolhe pelo texto da opção. */
export async function choose(field: Locator, option: string | RegExp) {
  await field.click();
  await field.page().getByRole("option", { name: option, exact: typeof option === "string" }).click();
}

type Goods = { operation: "PURCHASE" | "SALE"; issuer: string; issuerName?: string; month: string; number: number; amount: string };

/** Digita um documento de mercadoria com um item só. */
export async function registerGoods(page: Page, companyId: string, { operation, issuer, issuerName, month, number, amount }: Goods) {
  await page.goto(`/empresas/${companyId}/documentos/novo`);
  await choose(page.getByLabel("Operação"), operation === "SALE" ? "Venda" : "Compra");
  await page.getByLabel("Emitido em").fill(`${month}-01T10:00`);
  await page.getByLabel("Número", { exact: true }).fill(String(number));
  await page.getByRole("textbox", { name: /^Chave de acesso/ }).fill(invoiceKey(issuer, month, number));
  if (issuerName) await page.getByLabel("Nome do fornecedor").fill(issuerName);
  await page.getByLabel("Descrição").fill("Notebook");
  await page.getByRole("textbox", { name: /^NCM/ }).fill("84713012");
  await page.getByLabel("Quantidade").fill("1");
  await page.getByLabel("Valor do item").fill(amount);
  await page.getByRole("button", { name: "Registrar documento" }).click();
  await page.waitForURL(/registered=1/);
}

export async function createProfile(page: Page, name: string) {
  await page.goto("/perfis/novo");
  await page.getByLabel("Nome do perfil").fill(name);
  await page.getByRole("button", { name: "Criar perfil" }).click();
  await page.waitForURL(/\/perfis$/);
}

export async function saveInvoiceSettings(page: Page, companyId: string, profile: string, environment: "TEST" | "PRODUCTION") {
  await page.goto(`/empresas/${companyId}/emissao`);
  await page.getByLabel("Inscrição estadual").fill("110042490114");
  await page.getByLabel("Logradouro").fill("Rua XV de Novembro");
  await page.getByLabel("Número", { exact: true }).fill("100");
  await page.getByLabel("Bairro").fill("Centro");
  await page.getByLabel(/^Município/).fill("Tatuí");
  await page.getByLabel("CEP").fill("18270-000");
  await choose(page.getByLabel("Ambiente da SEFAZ"), environment === "TEST" ? /^Homologação/ : /^Produção/);
  await choose(page.getByLabel("Perfil de emissão da empresa"), profile);
  await page.getByRole("button", { name: "Salvar dados de emissão" }).click();
}

const API = process.env.E2E_API ?? "http://localhost:8080";
const KEYCLOAK = process.env.E2E_KEYCLOAK ?? "http://localhost:8180";

const isNamed = (value: unknown): value is { id: string; name: string } =>
  typeof value === "object" && value !== null && "id" in value && typeof value.id === "string" && "name" in value && typeof value.name === "string";

/** Chamada à API com o login de um usuário de desenvolvimento. */
async function apiAs(user: string) {
  const login = await fetch(`${KEYCLOAK}/realms/razao/protocol/openid-connect/token`, {
    method: "POST",
    body: new URLSearchParams({ grant_type: "password", client_id: "razao-cli", username: user, password: "razao" }),
  });
  const token: unknown = await login.json();
  if (typeof token !== "object" || token === null || !("access_token" in token)) throw new Error(`Login de ${user} falhou`);
  const headers = { Authorization: `Bearer ${String(token.access_token)}`, "Content-Type": "application/json" };

  return async (path: string, init: RequestInit = {}): Promise<unknown> => {
    const response = await fetch(`${API}${path}`, { ...init, headers });
    if (!response.ok) throw new Error(`${init.method ?? "GET"} ${path} respondeu ${response.status}`);
    return response.status === 204 ? null : response.json();
  };
}

async function idOf(list: Promise<unknown>, name: string) {
  const items = await list;
  const found = Array.isArray(items) ? items.filter(isNamed).find((item) => item.name === name) : undefined;
  if (!found) throw new Error(`Não achei ${name}`);
  return found.id;
}

/**
 * O administrador dá a função à pessoa em todas as empresas; sem função, tira o acesso dela.
 * Ninguém vê nada antes disso.
 */
export async function setRole(admin: string, user: string, role: string | null) {
  const person = await apiAs(user);
  const me = await person("/api/me");
  if (typeof me !== "object" || me === null || !("name" in me)) throw new Error(`Sem nome para ${user}`);
  const boss = await apiAs(admin);
  const roleId = role === null ? null : await idOf(boss("/api/team/roles"), role);
  const memberId = await idOf(boss("/api/team/members"), String(me.name));
  await boss(`/api/team/members/${memberId}`, { method: "PUT", body: JSON.stringify({ roleId, allCompanies: roleId !== null, taxIdRoots: [] }) });
}

/** O mês do filtro, AAAA-MM: o campo mostra MM/AAAA. */
export async function shownMonth(page: Page) {
  const [month, year] = (await page.getByLabel("Mês", { exact: true }).inputValue()).split("/");
  return `${year}-${month}`;
}
