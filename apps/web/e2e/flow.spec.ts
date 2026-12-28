import { readFile, writeFile } from "node:fs/promises";
import { expect, test, type Page } from "@playwright/test";
import { ACCOUNTANT, AUDITOR, VISITED, choose as pick, createCompany, createProfile, randomTaxId, registerGoods, saveInvoiceSettings, setRole, shownMonth } from "./support";

test.use({ storageState: ACCOUNTANT });

const suffix = Date.now().toString(36);
const profile = `Venda ${suffix}`;

async function fillInvoice(page: Page, companyId: string, recipientTaxId: string) {
  await page.goto(`/empresas/${companyId}/notas/nova`);
  await page.getByLabel("CPF ou CNPJ").fill(recipientTaxId);
  await page.getByLabel("Nome ou razão social").fill("Cliente da Silva Ltda");
  await page.getByLabel("Logradouro").fill("Av. Sete de Setembro");
  await page.getByLabel("Número", { exact: true }).fill("200");
  await page.getByLabel("Bairro").fill("Centro");
  await page.getByLabel("Município", { exact: true }).fill("Tatuí");
  await page.getByLabel("CEP").fill("18270-000");
  await page.getByLabel("Código", { exact: true }).fill("NTB-01");
  await page.getByLabel("Descrição").fill("Notebook 14 polegadas");
  await page.getByLabel("NCM").fill("84713012");
  await page.getByLabel("Qtd.").fill("2");
  await page.getByLabel("Valor unitário").fill("1.500,00");
}

test("a nota emitida vira compra do cliente, com crédito, e o cancelamento desfaz tudo", async ({ page }) => {
  test.setTimeout(120_000);
  const buyerTaxId = randomTaxId();
  const seller = await createCompany(page, `Vendedora ${suffix} Ltda`);
  const buyer = await createCompany(page, `Compradora ${suffix} Ltda`, buyerTaxId);
  await createProfile(page, profile);
  await saveInvoiceSettings(page, seller, profile, "PRODUCTION");
  await expect(page.getByRole("status").or(page.getByRole("alert")).filter({ hasText: "alv" })).toBeVisible();

  // Prévia: mostra os tributos e não gasta número.
  await fillInvoice(page, seller, buyerTaxId);
  await expect(page.getByText("Produção: vale como nota")).toBeVisible();
  await page.getByRole("button", { name: "Ver prévia dos tributos" }).click();
  await expect(page.getByText("R$ 3.000,00").first()).toBeVisible();
  // O React limparia os campos depois da prévia.
  await expect(page.getByLabel("Valor unitário")).toHaveValue("1.500,00");

  await page.getByRole("button", { name: "Emitir NF-e" }).click();
  await page.waitForURL(/\/notas\/[0-9a-f-]{36}$/);
  await expect(page.getByText("Autorizada", { exact: true })).toBeVisible();
  await expect(page.getByRole("heading", { name: "NF-e nº 1, série 1" })).toBeVisible();
  const invoiceUrl = page.url();

  const download = page.waitForEvent("download");
  await page.getByRole("link", { name: "Baixar XML" }).click();
  const xml = await (await download).path();
  expect(await readFile(xml, "utf8")).toContain("<nfeProc");
  const danfe = await page.request.get(`${new URL(invoiceUrl).origin}/notas/${invoiceUrl.split("/").at(-1)}/danfe`);
  expect(danfe.headers()["content-type"]).toContain("application/pdf");

  // O cliente importa o XML. O crédito espera confirmação.
  await page.goto(`/empresas/${buyer}/documentos/importar`);
  await page.getByLabel("Arquivos").setInputFiles({ name: "nota-procNFe.xml", mimeType: "text/xml", buffer: await readFile(xml) });
  await page.getByRole("button", { name: "Importar notas" }).click();
  await expect(page.getByText("1 nota registrada")).toBeVisible();
  await page.getByRole("button", { name: "Importar notas" }).click();
  await expect(page.getByText("1 repetida")).toBeVisible();

  await page.goto(`/empresas/${buyer}/apuracao`);
  await expect(page.getByText(/1 compra espera confirmação/)).toBeVisible();
  await page.getByRole("link", { name: "Conferir créditos" }).click();
  await page.getByRole("checkbox", { name: /Escolher a nota/ }).check();
  await page.getByRole("button", { name: "Confirmar créditos" }).click();
  await expect(page.getByText("Nenhuma compra espera confirmação", { exact: false })).toBeVisible();

  // Outra nota, que fica autorizada, e uma compra à espera: as telas de conferência visual usam as duas.
  await fillInvoice(page, seller, buyerTaxId);
  await page.getByRole("button", { name: "Emitir NF-e" }).click();
  await page.waitForURL(/\/notas\/[0-9a-f-]{36}$/);
  const active = page.url();
  await page.getByRole("link", { name: "Documento de venda" }).click();
  await expect(page.getByRole("button", { name: "Cancelar documento" })).toHaveCount(0);
  await writeFile(VISITED, JSON.stringify({ seller, invoice: new URL(active).pathname, document: new URL(page.url()).pathname }));

  // Carta de correção e cancelamento, com a confirmação do navegador.
  await page.goto(invoiceUrl);
  await page.getByRole("button", { name: "Escrever carta de correção" }).click();
  await page.getByLabel("Correção").fill("Complemento do endereço: sala 12");
  await page.getByRole("button", { name: "Enviar carta de correção" }).click();
  await expect(page.getByText("Carta de correção 1")).toBeVisible();

  const questions: string[] = [];
  page.on("dialog", (dialog) => {
    questions.push(dialog.message());
    void dialog.accept();
  });
  await page.getByRole("button", { name: "Cancelar nota" }).click();
  await page.getByLabel("Motivo do cancelamento").fill("Pedido desfeito antes da entrega");
  await page.getByRole("button", { name: "Cancelar nota" }).click();
  await expect(page.getByText("Cancelada", { exact: true })).toBeVisible();
  expect(questions).toEqual([expect.stringContaining("Não dá para desfazer")]);

  // A venda sai da apuração do vendedor, e a contabilidade fecha.
  await page.goto(`/empresas/${seller}/apuracao`);
  await expect(page.getByText(/^1 documento\b/)).toBeVisible();
  // Os lançamentos chegam alguns segundos depois da nota.
  await expect(async () => {
    await page.goto(`/empresas/${seller}/lancamentos`);
    await expect(page.getByText("Estorno de Venda NF 1", { exact: false })).toBeVisible({ timeout: 3_000 });
  }).toPass({ timeout: 20_000 });

  // O histórico mostra quem fez.
  await page.goto(`/empresas/${seller}/historico`);
  await expect(page.getByText(/autorizada para cancelamento aguardando/).first()).toBeVisible();
  await expect(page.getByText(/Mudou NF-e · Contador/).first()).toBeVisible();
});

test("a NFS-e com ISS retido vira venda, o cliente a importa, e o cancelamento desfaz tudo", async ({ page }) => {
  test.setTimeout(120_000);
  const buyerTaxId = randomTaxId();
  const provider = await createCompany(page, `Prestadora ${suffix} Ltda`);
  const buyer = await createCompany(page, `Tomadora ${suffix} Ltda`, buyerTaxId);

  // O serviço sai da lista nacional, com os códigos sugeridos.
  await page.goto("/servicos/novo");
  await page.getByLabel("Serviço da lista nacional").fill("contabilidade");
  await page.getByRole("button", { name: "Buscar serviço" }).click();
  await page.getByRole("link", { name: /^Escolher 17\.19\.01/ }).click();
  await page.getByLabel("Nome do serviço").fill(`Contabilidade ${suffix}`);
  await page.getByLabel("ISS do município (%)").fill("3");
  await page.getByLabel("Descrição").fill("Escrituração contábil do mês");
  await page.getByRole("button", { name: "Cadastrar serviço" }).click();
  await page.waitForURL(/\/servicos$/);

  await page.goto(`/empresas/${provider}/notas/servicos/nova`);
  await expect(page.getByText("Faltam os dados de NFS-e desta empresa.")).toBeVisible();
  await page.getByRole("main").getByRole("link", { name: "Emissão" }).last().click();
  await pick(page.getByLabel("Ambiente da NFS-e"), /^Produção/);
  await page.getByRole("button", { name: "Salvar dados da NFS-e" }).click();
  await expect(page.getByText("As próximas NFS-e saem em produção", { exact: false })).toBeVisible();

  const fill = async (amount: string) => {
    await page.goto(`/empresas/${provider}/notas/servicos/nova`);
    await pick(page.getByLabel("Serviço prestado"), `Contabilidade ${suffix}`);
    await page.getByLabel("Valor do serviço").fill(amount);
    await page.getByLabel("CPF ou CNPJ").fill(buyerTaxId);
    await page.getByLabel("Nome ou razão social").fill("Tomadora da Silva Ltda");
    await page.getByLabel("Logradouro").fill("Rua Onze de Agosto");
    await page.getByLabel("Número", { exact: true }).fill("50");
    await page.getByLabel("Bairro").fill("Centro");
    await page.getByLabel(/^Município/).fill("tatui");
    await page.getByLabel("CEP").fill("18270-000");
    await page.getByRole("checkbox", { name: /O cliente retém o ISS/ }).check();
  };
  await fill("2.000,00");
  // As sugestões aparecem enquanto se escreve, e o nome inexistente é recusado sem apagar o resto.
  await page.getByLabel(/^Município/).fill("tatu");
  await expect(page.getByRole("option", { name: "Tatuí - SP" })).toBeVisible();
  await page.getByLabel(/^Município/).fill("Tatuilândia");
  await page.getByRole("button", { name: "Ver prévia dos valores" }).click();
  await expect(page.getByText(/Nenhum município se chama "Tatuilândia"/).first()).toBeVisible();
  await expect(page.getByLabel("Valor do serviço")).toHaveValue("2.000,00");
  await page.getByLabel(/^Município/).fill("tatui");
  await page.getByRole("button", { name: "Ver prévia dos valores" }).click();
  const preview = page.locator("section", { has: page.getByRole("heading", { name: /^Prévia/ }) });
  await expect(preview).toContainText("R$ 60,00");

  await page.getByRole("button", { name: "Emitir NFS-e" }).click();
  await page.waitForURL(/\/notas\/servicos\/[0-9a-f-]{36}$/);
  await expect(page.getByText("Autorizada", { exact: true })).toBeVisible();
  // O cadastro diz 3%, mas quem manda é o município (5% no simulador): a tela avisa.
  await expect(page.getByText("O ISS saiu R$ 100,00. A previsão era R$ 60,00.")).toBeVisible();
  const invoiceUrl = page.url();
  const files = `${new URL(invoiceUrl).origin}/nfse/${invoiceUrl.split("/").at(-1)}`;
  const xml = await (await page.request.get(`${files}/xml`)).body();
  expect(xml.toString("utf8")).toContain("<NFSe ");
  expect((await page.request.get(`${files}/danfse`)).headers()["content-type"]).toContain("application/pdf");

  // O registro contábil separa o ISS que o cliente segurou.
  await page.getByRole("link", { name: "Documento de venda" }).click();
  await expect(page.getByText("ISS retido")).toBeVisible();
  await expect(page.getByText("A receber do cliente")).toBeVisible();
  const document = page.url();

  await page.goto(`/empresas/${buyer}/documentos/importar`);
  await page.getByLabel("Arquivos").setInputFiles({ name: "nfse.xml", mimeType: "text/xml", buffer: xml });
  await page.getByRole("button", { name: "Importar notas" }).click();
  await expect(page.getByText("1 nota registrada")).toBeVisible();

  // Uma segunda nota, que fica valendo, para as telas de conferência visual.
  await fill("750,00");
  await page.getByRole("button", { name: "Emitir NFS-e" }).click();
  await page.waitForURL(/\/notas\/servicos\/[0-9a-f-]{36}$/);
  const visited = JSON.parse(await readFile(VISITED, "utf8").catch(() => "{}"));
  await writeFile(
    VISITED,
    JSON.stringify({ ...visited, provider, serviceInvoice: new URL(page.url()).pathname, serviceDocument: new URL(document).pathname }),
  );

  await page.goto(invoiceUrl);
  page.once("dialog", (dialog) => void dialog.accept());
  await page.getByRole("button", { name: "Cancelar nota" }).click();
  await page.getByLabel("Explique").fill("O contrato foi desfeito antes do mês começar");
  await page.getByRole("button", { name: "Cancelar nota" }).click();
  await expect(page.getByText("Cancelada", { exact: true })).toBeVisible();
  await expect(page.getByRole("link", { name: "XML do cancelamento" })).toBeVisible();

  // Só a segunda venda conta no mês.
  await page.goto(`/empresas/${provider}/apuracao`);
  await expect(page.getByText(/^1 documento\b/)).toBeVisible();
  await page.goto(`/empresas/${provider}/notas/servicos`);
  await expect(page.getByRole("row", { name: /750,00/ })).toContainText("Autorizada");
  await expect(page.getByRole("row", { name: /2\.000,00/ })).toContainText("Cancelada");
});

test("serviço comprado e digitado: o que foi retido sai do valor a pagar ao fornecedor", async ({ page }) => {
  const company = await createCompany(page, `Contratante ${suffix} Ltda`);
  await page.goto(`/empresas/${company}/apuracao`);
  const month = await shownMonth(page);
  await page.goto(`/empresas/${company}/documentos/novo`);
  await pick(page.getByLabel("Modelo"), "Nota de serviço (NFS-e)");
  await page.getByLabel("Emitido em").fill(`${month}-02T10:00`);
  await page.getByLabel("Número", { exact: true }).fill("77");
  await page.getByLabel("CNPJ ou CPF do fornecedor").fill(randomTaxId());
  await page.getByLabel("Nome do fornecedor").fill("Limpeza Boa Ltda");
  await page.getByLabel("Data do serviço").fill(`${month}-01`);
  await page.getByLabel("Tributos federais retidos").fill("46,50");
  await page.getByRole("checkbox", { name: /^ISS retido/ }).check();
  await page.getByLabel("Descrição").fill("Limpeza do escritório");
  await page.getByRole("textbox", { name: /^NBS/ }).fill("118032100");
  await page.getByLabel("Quantidade").fill("1");
  await page.getByLabel("Valor do item").fill("1.000,00");
  await page.getByLabel("ISS do item").fill("50,00");
  await page.getByLabel("Código do serviço").fill("071002");
  await page.getByRole("button", { name: "Registrar documento" }).click();
  await page.waitForURL(/registered=1/);

  const amount = async (label: string) => {
    const text = await page.locator("dl > div", { has: page.getByText(label, { exact: true }) }).locator("dd").innerText();
    return Number(text.replace(/[^\d,]/g, "").replace(",", "."));
  };
  await expect(page.getByText("A pagar ao fornecedor")).toBeVisible();
  expect(await amount("ISS retido")).toBe(50);
  expect(await amount("Tributos federais retidos")).toBe(46.5);
  expect(await amount("A pagar ao fornecedor")).toBeCloseTo((await amount("Total do documento")) - 96.5, 2);
  await expect(page.getByText(/Serviço 07\.10\.02/)).toBeVisible();
});

test("a Receita confirma o crédito sozinha, mostra a nota que falta e devolve o DARF", async ({ page }) => {
  const taxId = randomTaxId();
  const company = await createCompany(page, `Conferida ${suffix} Ltda`, taxId);
  await page.goto(`/empresas/${company}/apuracao`);
  const month = await shownMonth(page);

  const register = (operation: "PURCHASE" | "SALE", number: number, amount: string) =>
    registerGoods(page, company, { operation, issuer: operation === "SALE" ? taxId : randomTaxId(), month, number, amount });
  await register("PURCHASE", 501, "1.000,00");
  await register("SALE", 1, "5.000,00");

  await page.getByRole("link", { name: "Receita Federal" }).click();
  await page.getByLabel("client_id").fill("credencial-de-teste");
  await page.getByLabel("client_secret").fill("segredo-de-teste");
  await page.getByRole("button", { name: "Guardar credencial" }).click();
  // Primeiro extrato: chega sozinho, sem ninguém pedir de novo nem recarregar a página.
  const purchase = page.getByRole("row", { name: /NF-e 501/ });
  await expect(purchase).toContainText("Bate", { timeout: 45_000 });
  await expect(purchase).toContainText("Crédito confirmado");
  await expect(page.getByText("segredo-de-teste")).toHaveCount(0);

  // Registrada depois do extrato: a Receita ainda não a tem, e o crédito continua esperando.
  await register("PURCHASE", 502, "300,00");
  await page.goto(`/empresas/${company}/receita?outcome=MISSING_THERE`);
  await expect(page.getByRole("row", { name: /NF-e 502/ })).toContainText("Só no Razão");
  await expect(page.getByRole("row", { name: /NF-e 501/ })).toHaveCount(0);

  // 10,4% de 5.000,00 menos o crédito das compras de 1.000,00 e de 300,00.
  await page.getByRole("button", { name: "Gerar DARF" }).click();
  await expect(page.getByText("Código de barras", { exact: true })).toBeVisible({ timeout: 45_000 });
  await expect(page.getByText("R$ 384,80").first()).toBeVisible();

  const visited = JSON.parse(await readFile(VISITED, "utf8").catch(() => "{}"));
  await writeFile(VISITED, JSON.stringify({ ...visited, checked: company }));
});

test("grade ou cards: os mesmos dados em todas as listas, e a escolha fica guardada", async ({ page }) => {
  test.setTimeout(120_000);
  // Nome comprido e sem espaço: é o que estoura um card.
  const company = await createCompany(page, `Distribuidora${suffix}DeMateriaisEletricosEHidraulicosDoInteriorPaulista Ltda`);
  await page.goto(`/empresas/${company}/apuracao`);
  const month = await shownMonth(page);
  for (const number of [601, 602, 603]) {
    await registerGoods(page, company, { operation: "PURCHASE", issuer: randomTaxId(), issuerName: `Fornecedor ${number} Ltda`, month, number, amount: `${number},00` });
  }
  const visited = JSON.parse(await readFile(VISITED, "utf8"));
  await writeFile(VISITED, JSON.stringify({ ...visited, buyer: company }));

  const table = page.locator("main table");
  const cards = page.locator("main ul > li");
  const choose = async (view: "Grade" | "Cards") => {
    await page.getByRole("button", { name: view, exact: true }).click();
    await expect(page.getByRole("button", { name: view, exact: true })).toHaveAttribute("aria-pressed", "true");
    await expect(table).toHaveCount(view === "Grade" ? 1 : 0);
  };
  const lines = (text: string) => text.split(/[\n\t]/).map((line) => line.trim()).filter(Boolean);

  const lists = {
    empresas: "/empresas",
    perfis: "/perfis",
    serviços: "/servicos",
    "busca de serviço": "/servicos/novo?search=manuten%C3%A7%C3%A3o",
    "NF-e": `/empresas/${visited.seller}/notas`,
    "NFS-e": `/empresas/${visited.provider}/notas/servicos`,
    documentos: `/empresas/${company}/documentos`,
    créditos: `/empresas/${company}/creditos`,
  };
  for (const [name, path] of Object.entries(lists)) {
    await page.goto(path);
    await choose("Grade");
    const rows = await table.locator("tbody tr").allInnerTexts();
    const headers = lines((await table.locator("thead").innerText()) ?? "");
    expect(rows.length, name).toBeGreaterThan(0);
    await choose("Cards");
    await expect(cards, name).toHaveCount(rows.length);
    const texts = await cards.allInnerTexts();
    rows.forEach((row, index) => {
      for (const line of lines(row)) expect(texts[index], `${name}, item ${index + 1}`).toContain(line);
    });
    // Valor sem rótulo não diz nada: as colunas de número levam o nome para o card.
    for (const header of headers.filter((label) => ["Valor", "Total", "CBS", "IBS", "ISS", "CNPJ", "CFOP"].includes(label))) {
      expect(lines(texts[0]), `${name}, rótulo ${header}`).toContain(header);
    }
  }

  // No card não há cabeçalho de coluna: o título precisa dizer que nota é.
  await page.goto(lists["NF-e"]);
  await expect(cards.getByRole("link", { name: "NF-e 2, série 1", exact: true })).toBeVisible();
  await page.goto(lists["NFS-e"]);
  await expect(cards.getByRole("link", { name: "NFS-e 2", exact: true })).toBeVisible();

  // Vale para a próxima lista, depois de recarregar e com filtro.
  await page.goto(lists.créditos);
  await expect(cards).toHaveCount(3);
  await page.reload();
  await expect(cards).toHaveCount(3);
  await page.getByRole("link", { name: "Documentos", exact: true }).click();
  await expect(cards).toHaveCount(3);
  // Pelo nome: a busca também olha a chave de acesso, e a sorteada pode conter "602".
  await page.getByLabel("Buscar").fill("Fornecedor 602");
  await page.getByRole("button", { name: "Filtrar" }).click();
  await expect(cards).toHaveCount(1);
  await choose("Grade");
  await expect(table.locator("tbody tr")).toHaveCount(1);
  await expect(page.getByLabel("Buscar")).toHaveValue("Fornecedor 602");
  await choose("Cards");

  // O card inteiro abre o documento, não só o título.
  await cards.first().getByText("Fornecedor 602 Ltda").click({ force: true });
  await page.waitForURL(/\/documentos\/[0-9a-f-]{36}$/);

  // Os arquivos do card baixam em vez de abrir a nota.
  await page.goto(lists["NF-e"]);
  const download = page.waitForEvent("download");
  await cards.first().getByRole("link", { name: /^XML da nota/ }).click();
  expect((await download).suggestedFilename()).toMatch(/\.xml$/);
  await expect(page).toHaveURL(/\/notas$/);

  // Trocar de visão não perde o que já estava escolhido, e dá para confirmar pelos cards.
  await page.goto(lists.créditos);
  await choose("Grade");
  await page.getByRole("checkbox", { name: "Escolher a nota 602" }).check();
  await choose("Cards");
  await expect(page.getByRole("checkbox", { name: "Escolher a nota 602" })).toBeChecked();
  await expect(page.getByRole("checkbox", { name: "Escolher a nota 601" })).not.toBeChecked();
  await expect(page.getByText(/^1 nota,/)).toBeVisible();
  await page.getByRole("button", { name: "Confirmar créditos" }).click();
  await expect(cards).toHaveCount(2);
  await expect(page.getByRole("checkbox", { name: "Escolher a nota 602" })).toHaveCount(0);
});

test("lançamento manual que não fecha é recusado sem apagar o formulário, e o certo pode ser estornado", async ({ page }) => {
  const company = await createCompany(page, `Lançadora ${suffix} Ltda`);
  await page.goto(`/empresas/${company}/lancamentos/novo`);
  await page.getByLabel("Histórico").fill("Integralização de capital");
  await pick(page.getByLabel("Conta").nth(0), /^1\.1\.1\.02\b/);
  await pick(page.getByLabel("Conta").nth(1), /^2\.3\.1\.01\b/);
  await page.getByLabel("Valor").nth(0).fill("10.000,00");
  await page.getByLabel("Valor").nth(1).fill("9.000,00");
  await page.getByRole("button", { name: "Registrar lançamento" }).click();
  await expect(page.getByRole("link", { name: "CTB-002" })).toBeVisible();
  await expect(page.getByLabel("Histórico")).toHaveValue("Integralização de capital");

  await page.getByLabel("Valor").nth(1).fill("10.000,00");
  await page.getByRole("button", { name: "Registrar lançamento" }).click();
  await expect(page.getByText("Lançamento registrado.")).toBeVisible();

  await page.getByRole("button", { name: "Estornar" }).click();
  await page.getByLabel("Motivo").fill("Valor errado");
  await page.getByRole("button", { name: "Estornar lançamento" }).click();
  await expect(page.getByText("Estornado", { exact: true })).toBeVisible();

  await page.getByRole("link", { name: "Balancete" }).click();
  await expect(page.getByRole("row", { name: /Totais/ })).toContainText("20.000,00");
});

test("o mês fechado recusa nota nova, e reabrir guarda o motivo", async ({ page }) => {
  const company = await createCompany(page, `Fechadora ${suffix} Ltda`);
  await page.goto(`/empresas/${company}/apuracao`);
  const current = await shownMonth(page);
  const [year, number] = current.split("-").map(Number);
  const previous = new Date(Date.UTC(year, number - 2, 1)).toISOString().slice(0, 7);
  // O mês corrente ainda não terminou: não há o que fechar.
  await expect(page.getByRole("button", { name: /^Fechar/ })).toHaveCount(0);

  const register = async (documentNumber: string) => {
    await page.goto(`/empresas/${company}/documentos/novo`);
    await pick(page.getByLabel("Operação"), "Venda");
    await page.getByLabel("Emitido em").fill(`${previous}-10T10:00`);
    await page.getByLabel("Número", { exact: true }).fill(documentNumber);
    await page.getByLabel("Descrição").fill("Notebook");
    await page.getByRole("textbox", { name: /^NCM/ }).fill("84713012");
    await page.getByLabel("Quantidade").fill("1");
    await page.getByLabel("Valor do item").fill("1.000,00");
    await page.getByRole("button", { name: "Registrar documento" }).click();
  };
  await register("10");
  await page.waitForURL(/registered=1/);

  await page.goto(`/empresas/${company}/apuracao?period=${previous}`);
  page.once("dialog", (dialog) => void dialog.accept());
  await page.getByRole("button", { name: /^Fechar/ }).click();
  await expect(page.getByText("Fechado", { exact: true })).toBeVisible();

  await register("11");
  await expect(page.getByRole("link", { name: "APU-004" })).toBeVisible();

  await page.goto(`/empresas/${company}/apuracao?period=${previous}`);
  await page.getByRole("button", { name: /^Reabrir/ }).click();
  await page.getByLabel("Motivo").fill("Faltou uma nota");
  await page.getByRole("button", { name: "Reabrir mês" }).click();
  await expect(page.getByText("Aberto", { exact: true })).toBeVisible();
  await expect(page.getByText(/Reaberto em .*: Faltou uma nota/)).toBeVisible();
});

test("Simples Nacional: a alíquota do mês é informada, e o crédito não aparece", async ({ page }) => {
  await page.goto("/empresas");
  await page.getByRole("button", { name: "Nova empresa" }).click();
  await page.getByLabel("CNPJ").fill(randomTaxId());
  await page.getByLabel("Razão social").fill(`Simples ${suffix} Ltda`);
  await page.getByLabel("Município").fill("Tatuí - SP");
  await pick(page.getByLabel("Regime"), "Simples Nacional");
  await page.getByRole("button", { name: "Cadastrar empresa" }).click();
  await page.waitForURL(/\/emissao$/);
  await expect(page.getByRole("link", { name: "Créditos" })).toHaveCount(0);

  await page.getByRole("link", { name: "Alíquotas do Simples" }).click();
  await page.getByRole("button", { name: /Informar alíquotas de janeiro/ }).click();
  await page.getByLabel("Efetiva (%)").fill("4,5");
  await page.getByLabel("Parte da CBS").fill("5");
  await page.getByLabel("Parte do IBS").fill("0,1");
  await page.getByRole("button", { name: "Salvar alíquotas" }).click();
  // As partes não podem passar do todo.
  await expect(page.getByRole("alert").filter({ hasText: "Corrija os campos" })).toBeVisible();
  await page.getByLabel("Parte da CBS").fill("0,6");
  await page.getByRole("button", { name: "Salvar alíquotas" }).click();
  await expect(page.getByText("4,5%")).toBeVisible();
});

test.describe("auditor", () => {
  test.use({ storageState: AUDITOR });

  test("consulta tudo e não vê botão que grava", async ({ page }) => {
    await page.goto("/empresas");
    await expect(page.getByRole("heading", { name: "Empresas" })).toBeVisible();
    await expect(page.getByRole("button", { name: "Nova empresa" })).toHaveCount(0);
    await page.goto("/perfis");
    await expect(page.getByRole("link", { name: "Novo perfil" })).toHaveCount(0);
    await page.goto("/perfis/novo");
    await expect(page.getByText("Sua função permite consultar")).toBeVisible();
    await page.goto("/servicos");
    await expect(page.getByRole("heading", { name: "Serviços" })).toBeVisible();
    await expect(page.getByRole("link", { name: "Novo serviço" })).toHaveCount(0);
    // A visão em cards é outra montagem da lista: também não pode oferecer o que o auditor não faz.
    await page.getByRole("button", { name: "Cards", exact: true }).click();
    await expect(page.locator("main ul > li").first()).toBeVisible();
    await expect(page.getByRole("button", { name: /^Remover/ })).toHaveCount(0);
    await page.goto("/servicos/novo");
    await expect(page.getByText("Sua função permite consultar")).toBeVisible();
  });
});

test("o administrador libera quem entrou pela primeira vez", async ({ browser }) => {
  // Volta ao começo, caso uma execução anterior já tenha liberado.
  await setRole("admin.tatui", "atendente.tatui", null);
  const signIn = async (user: string) => {
    const context = await browser.newContext({ storageState: { cookies: [], origins: [] } });
    const page = await context.newPage();
    await page.goto("/login");
    await page.getByRole("button", { name: /^Entrar/ }).click();
    await page.locator("#username").fill(user);
    await page.locator("#password").fill("razao");
    await page.locator("#kc-login").click();
    await expect(page.getByRole("button", { name: "Sair" })).toBeVisible();
    return { context, page };
  };

  const attendant = await signIn("atendente.tatui");
  await expect(attendant.page.getByRole("heading", { name: "Seu acesso ainda não foi liberado" })).toBeVisible();

  const admin = await signIn("admin.tatui");
  await admin.page.getByRole("link", { name: "Equipe" }).click();
  const card = admin.page.getByRole("region", { name: "Atendente Tatuí" });
  await pick(card.getByLabel("Função"), "Atendente");
  await card.getByRole("checkbox", { name: /^Todas/ }).check();
  await card.getByRole("button", { name: "Salvar acesso" }).click();
  await expect(card.getByText("Acesso salvo.")).toBeVisible();

  await attendant.page.reload();
  await expect(attendant.page.getByRole("heading", { name: "Empresas" })).toBeVisible();
  await expect(attendant.page.getByRole("link", { name: "Equipe" })).toHaveCount(0);
  await expect(attendant.page.getByRole("button", { name: "Nova empresa" })).toHaveCount(0);
  await attendant.page.goto("/equipe");
  await expect(attendant.page.getByRole("heading", { name: "Sem acesso" })).toBeVisible();

  await attendant.context.close();
  await admin.context.close();
});

test("sair encerra também a sessão do Keycloak", async ({ browser }) => {
  // Conta nova só para este teste: sair com a sessão guardada derrubaria os outros.
  const context = await browser.newContext({ storageState: { cookies: [], origins: [] } });
  const page = await context.newPage();
  await page.goto("/login");
  await page.getByRole("button", { name: /^Entrar/ }).click();
  await page.locator("#username").fill("contador.curitiba");
  await page.locator("#password").fill("razao");
  await page.locator("#kc-login").click();
  await expect(page.getByRole("heading", { name: "Empresas" })).toBeVisible();
  await page.getByRole("button", { name: "Sair" }).click();
  await expect(page).toHaveURL(/\/login/);
  await page.getByRole("button", { name: /^Entrar/ }).click();
  // Se a sessão tivesse ficado no Keycloak, entraria direto, sem pedir senha.
  await expect(page.locator("#password")).toBeVisible();
  await context.close();
});
