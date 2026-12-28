package dev.azbito.razao.e2e;

import static dev.azbito.razao.e2e.ApiClient.randomTaxId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;

import dev.azbito.razao.e2e.ApiClient.Response;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

/**
 * Testes ponta a ponta contra o sistema inteiro no ar: API, Calculadora de Tributos REAL da
 * Receita, Keycloak, PostgreSQL e Kafka. Nada é simulado.
 *
 * <pre>
 * RAZAO_CLOCK_OFFSET=P120D docker compose up -d --build --wait razao
 * ./mvnw -Pe2e verify
 * </pre>
 *
 * O relógio da API vai adiantado porque o teste registra e fecha março de 2027, o primeiro mês com
 * CBS e IBS cobrados. Alíquotas de 2027: CBS 10,4%, IBS 0,05% do estado e 0,05% do município.
 */
class RazaoE2E {

    private static final Duration WAIT = Duration.ofSeconds(30);
    private static final String PERIOD = "2027-03";

    private static ApiClient accountant;
    private static ApiClient auditor;
    private static ApiClient otherAccountant;

    @BeforeAll
    static void login() {
        accountant = ApiClient.asUser("contador.tatui");
        auditor = ApiClient.asUser("auditor.tatui");
        otherAccountant = ApiClient.asUser("contador.curitiba");
        // Ninguém vê nada até o administrador liberar.
        var admin = ApiClient.asUser("admin.tatui");
        release(admin, accountant, "Contador");
        release(admin, auditor, "Auditor");
        release(ApiClient.asUser("admin.curitiba"), otherAccountant, "Contador");
    }

    /** A primeira chamada registra a pessoa; o administrador dá a função em todas as empresas. */
    private static void release(ApiClient admin, ApiClient person, String role) {
        String name = person.get("/api/me").json().get("name").asString();
        String roleId = byName(admin.get("/api/team/roles").json(), role).get("id").asString();
        String memberId = byName(admin.get("/api/team/members").json(), name).get("id").asString();
        var saved = admin.put("/api/team/members/" + memberId,
            "{\"roleId\":\"" + roleId + "\",\"allCompanies\":true,\"taxIdRoots\":[]}");
        assertThat(saved.status()).as("liberar %s", name).isEqualTo(204);
    }

    private static JsonNode byName(JsonNode list, String name) {
        for (JsonNode item : list) {
            if (name.equals(item.get("name").asString())) {
                return item;
            }
        }
        throw new AssertionError("não achei " + name + " em " + list);
    }

    @Test
    @DisplayName("Venda e compra passam pela calculadora real e viram lançamentos, apuração e eventos no Kafka")
    void fullFlow() {
        String company = createCompany(accountant);

        // ---- Venda: arroz da cesta básica (redução de 100%) + curso (educação, redução de 60%)
        Response sale = accountant.post("/api/companies/" + company + "/documents", """
            {"type":"SALE","model":"55","number":"1001","issuedAt":"2027-03-10T10:00:00-03:00",
             "items":[
               {"description":"Arroz tipo 1","commodityCode":"10063021","taxSituation":"200","taxClassification":"200003",
                "quantity":20,"unit":"KG","amount":100.00},
               {"description":"Curso livre","serviceCode":"122011200","taxSituation":"200","taxClassification":"200028",
                "quantity":1,"unit":"UN","amount":1200.00}]}
            """);
        assertThat(sale.status()).as(sale.body().toString()).isEqualTo(201);

        JsonNode rice = sale.json().get("items").get(0);
        JsonNode course = sale.json().get("items").get(1);
        assertThat(dec(rice, "cbs")).as("cesta básica: redução de 100%").isZero();
        // R$ 1.200,00 com redução de 60%: 10,4% vira 4,16%.
        assertThat(dec(course, "cbsRate")).isEqualByComparingTo("4.16");
        assertThat(dec(course, "cbs")).isEqualByComparingTo("49.92");
        assertThat(dec(course, "ibsState")).isEqualByComparingTo("0.24");
        assertThat(dec(course, "ibsCity")).isEqualByComparingTo("0.24");
        assertThat(course.get("calculationNote").asString())
            .contains("CBS: Operação", "IBS UF: Operação", "IBS Município: Operação").doesNotContain("null");
        assertThat(sale.json().get("simulatedCalculation").asBoolean())
            .as("alíquotas de 2027 informadas pelo sistema: calculadora marca como simulado").isTrue();

        // ---- Compra: notebook, tributação integral. O crédito nasce pendente.
        Response purchase = accountant.post("/api/companies/" + company + "/documents", """
            {"type":"PURCHASE","model":"55","number":"55870","issuedAt":"2027-03-12T14:30:00-03:00",
             "counterparty":{"taxId":"11444777000161","name":"Fornecedor LTDA"},
             "items":[{"description":"Notebook","commodityCode":"84713012","taxSituation":"000","taxClassification":"000001",
                       "quantity":1,"unit":"UN","amount":3000.00}]}
            """);
        assertThat(purchase.status()).as(purchase.body().toString()).isEqualTo(201);
        assertThat(dec(purchase.json(), "cbs")).isEqualByComparingTo("312.00");
        assertThat(dec(purchase.json(), "ibsState")).isEqualByComparingTo("1.50");

        // ---- Apuração: compra sem confirmação aparece, mas não abate nada
        JsonNode before = taxPeriod(company);
        assertThat(before.get("documentCount").asInt()).isEqualTo(2);
        assertThat(before.get("collected").asBoolean()).as("março de 2027 é o primeiro mês com cobrança").isTrue();
        assertThat(dec(before, "debitCbs")).isEqualByComparingTo("49.92");
        assertThat(dec(before, "creditCbs")).isZero();
        assertThat(dec(before, "pendingCreditCbs")).isEqualByComparingTo("312.00");
        assertThat(dec(before, "cbsPayable")).isEqualByComparingTo("49.92");

        // ---- O contador confirma o crédito, que fica maior que o débito da venda
        Response confirmation = accountant.post("/api/companies/" + company + "/credit-confirmations", """
            {"documentIds":["%s"],"period":"%s"}
            """.formatted(purchase.json().get("id").asString(), PERIOD));
        assertThat(confirmation.status()).as(confirmation.body().toString()).isEqualTo(200);
        JsonNode confirmed = taxPeriod(company);
        assertThat(dec(confirmed, "creditCbs")).isEqualByComparingTo("312.00");
        assertThat(dec(confirmed, "pendingCreditCbs")).isZero();
        assertThat(dec(confirmed, "cbsPayable")).isZero();
        assertThat(dec(confirmed, "cbsCreditBalance")).isEqualByComparingTo("262.08");

        // ---- Contabilidade (assíncrona): venda, compra e confirmação do crédito, com o balancete fechando
        String entries = "/api/companies/" + company + "/journal-entries?from=2027-03-01&to=2027-03-31";
        await().atMost(WAIT).untilAsserted(() -> assertThat(total(entries)).isEqualTo(3));

        JsonNode trialBalance = accountant.get("/api/companies/" + company + "/trial-balance?from=2027-03-01&to=2027-03-31").json();
        assertThat(trialBalance.get("balanced").asBoolean()).isTrue();
        assertThat(balance(trialBalance, "1.1.4.01")).as("CBS a recuperar").isEqualByComparingTo("312.00");
        assertThat(balance(trialBalance, "2.1.3.01")).as("CBS a recolher").isEqualByComparingTo("49.92");

        // ---- Fechamento: compensa o débito com o crédito (lançamento de apuração)
        Response closing = accountant.post("/api/companies/" + company + "/tax-periods/" + PERIOD + "/close");
        assertThat(closing.status()).as(closing.body().toString()).isEqualTo(200);
        assertThat(closing.json().get("status").asString()).isEqualTo("CLOSED");
        await().atMost(WAIT).untilAsserted(() -> assertThat(total(entries)).isEqualTo(4));

        JsonNode after = accountant.get("/api/companies/" + company + "/trial-balance?from=2027-03-01&to=2027-03-31").json();
        assertThat(balance(after, "2.1.3.01")).as("CBS a recolher zerada pela compensação").isZero();
        assertThat(balance(after, "1.1.4.01")).as("crédito que sobra para abril").isEqualByComparingTo("262.08");

        // ---- Eventos externalizados para o Kafka, com a empresa como chave
        assertThat(readTopic("razao.fiscal.document-registered", company, 2)).hasSize(2);
        assertThat(readTopic("razao.tax-period.closed", company, 1)).hasSize(1);
    }

    @Test
    @DisplayName("Erro de classificação vindo da calculadora volta como 422 com a mensagem da Receita")
    void calculatorRejectsUnlinkedCommodityCode() {
        String company = createCompany(accountant);

        Response r = accountant.post("/api/companies/" + company + "/documents", """
            {"type":"SALE","model":"55","number":"2","issuedAt":"2027-03-10T10:00:00-03:00",
             "items":[{"description":"Carne","commodityCode":"02013000","taxSituation":"200","taxClassification":"200035",
                       "quantity":1,"unit":"KG","amount":80.00}]}
            """);

        assertThat(r.status()).isEqualTo(422);
        assertThat(r.json().get("code").asString()).isEqualTo("FIS-002");
        assertThat(r.json().get("detail").asString()).contains("02013000");
        assertThat(accountant.get("/api/companies/" + company + "/documents?period=" + PERIOD).json().get("total").asInt())
            .as("documento rejeitado não é gravado").isZero();
    }

    @Test
    @DisplayName("Mesma NF-e não entra duas vezes na mesma empresa")
    void duplicateDocument() {
        String company = createCompany(accountant);
        String key = ApiClient.randomKey("2703", 7);
        String invoice = """
            {"type":"PURCHASE","model":"55","accessKey":"%s","number":"7","issuedAt":"2027-03-05T09:00:00-03:00",
             "items":[{"description":"Notebook","commodityCode":"84713012","taxSituation":"000","taxClassification":"000001",
                       "quantity":1,"unit":"UN","amount":100.00}]}
            """.formatted(key);

        assertThat(accountant.post("/api/companies/" + company + "/documents", invoice).status()).isEqualTo(201);
        assertThat(accountant.post("/api/companies/" + company + "/documents", invoice).status()).isIn(409, 422);
    }

    @Test
    @DisplayName("Segurança: sem token, papel errado e outro escritório")
    void security() {
        String company = createCompany(accountant);

        Response withoutToken = ApiClient.anonymous().get("/api/companies");
        assertThat(withoutToken.status()).as("sem token").isEqualTo(401);
        assertThat(withoutToken.json().get("code").asString()).isEqualTo("AUT-001");
        assertThat(auditor.get("/api/companies/" + company).status()).as("auditor lê").isEqualTo(200);
        Response auditorWriting = auditor.post("/api/companies", newCompany(randomTaxId()));
        assertThat(auditorWriting.status()).as("auditor não escreve").isEqualTo(403);
        assertThat(auditorWriting.json().get("code").asString()).isEqualTo("AUT-002");
        Response otherTenant = otherAccountant.inLanguage("en").get("/api/companies/" + company);
        assertThat(otherTenant.status()).as("outro escritório não enxerga (RLS)").isEqualTo(404);
        assertThat(otherTenant.json().get("code").asString()).isEqualTo("EMP-001");
        assertThat(otherTenant.json().get("detail").asString()).isEqualTo("Company " + company + " not found.");
        assertThat(otherAccountant.get("/api/companies").json().findValues("id").stream().map(JsonNode::asString))
            .doesNotContain(company);
    }

    @Test
    @DisplayName("NCM que não existe volta com a explicação da Receita")
    void unknownCode() {
        String company = createCompany(accountant);

        Response r = accountant.post("/api/companies/" + company + "/documents", """
            {"type":"PURCHASE","model":"55","number":"1","issuedAt":"2027-03-10T10:00:00-03:00",
             "counterparty":{"taxId":"11444777000161"},
             "items":[{"description":"Item","commodityCode":"00000000","taxSituation":"000","taxClassification":"000001",
                       "quantity":1,"unit":"UN","amount":10.00}]}
            """);

        assertThat(r.status()).isEqualTo(422);
        assertThat(r.json().get("detail").asString()).contains("00000000", "não encontrada").doesNotContain("HTTP 404");
    }

    @Test
    @DisplayName("Lançamento manual desbalanceado é recusado e estorno inverte o original")
    void manualEntryAndReversal() {
        String company = createCompany(accountant);
        String url = "/api/companies/" + company + "/journal-entries";

        Response wrong = accountant.post(url, """
            {"postedOn":"2027-03-02","memo":"Integralização","lines":[
              {"account":"1.1.1.02","side":"D","amount":10000.00},
              {"account":"2.3.1.01","side":"C","amount":9000.00}]}
            """);
        assertThat(wrong.status()).isEqualTo(422);

        Response right = accountant.post(url, """
            {"postedOn":"2027-03-02","memo":"Integralização de capital","lines":[
              {"account":"1.1.1.02","side":"D","amount":10000.00},
              {"account":"2.3.1.01","side":"C","amount":10000.00}]}
            """);
        assertThat(right.status()).as(right.body().toString()).isEqualTo(201);

        String id = right.json().get("id").asString();
        Response reversal = accountant.post("/api/journal-entries/" + id + "/reversal",
            "{\"postedOn\":\"2027-03-03\",\"reason\":\"valor errado\"}");
        assertThat(reversal.status()).isEqualTo(201);
        assertThat(reversal.json().get("origin").asString()).isEqualTo("REVERSAL");
        assertThat(reversal.json().get("memo").asString())
            .isEqualTo("Estorno de Integralização de capital (02/03/2027): valor errado");

        assertThat(accountant.post("/api/journal-entries/" + id + "/reversal",
            "{\"postedOn\":\"2027-03-03\",\"reason\":\"de novo\"}").status()).as("só um estorno por lançamento").isEqualTo(422);

        JsonNode trialBalance = accountant.get("/api/companies/" + company + "/trial-balance?from=2027-03-01&to=2027-03-31").json();
        assertThat(balance(trialBalance, "1.1.1.02")).as("bancos zerado após estorno").isZero();
    }

    @Test
    @DisplayName("Logo da empresa vai pro bucket (R2/MinIO) e volta por URL assinada")
    void companyLogo() throws IOException {
        String company = createCompany(accountant);
        String url = "/api/companies/" + company + "/logo";
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB), "png", out);
        byte[] png = out.toByteArray();

        Response sending = accountant.putFile(url, "file", "logo.png", "image/png", png);
        assertThat(sending.status()).as(sending.body().toString()).isEqualTo(200);
        String presignedUrl = sending.json().get("url").asString();
        assertThat(ApiClient.download(presignedUrl).body()).as("download direto do bucket").isEqualTo(png);

        assertThat(auditor.get(url).status()).as("auditor vê o logo").isEqualTo(200);
        assertThat(auditor.putFile(url, "file", "logo.png", "image/png", png).status())
            .as("auditor não troca o logo").isEqualTo(403);
        assertThat(otherAccountant.get(url).status()).as("outro escritório").isEqualTo(404);
        assertThat(accountant.putFile(url, "file", "logo.png", "image/png", "<svg/>".getBytes()).status())
            .as("conteúdo que não é imagem").isEqualTo(422);

        assertThat(accountant.delete(url).status()).isEqualTo(204);
        assertThat(accountant.get(url).status()).isEqualTo(404);
        assertThat(ApiClient.download(presignedUrl).statusCode()).as("objeto apagado do bucket").isEqualTo(404);
    }

    @Test
    @DisplayName("Emissão de NF-e: perfil do escritório, calculadora real, XML assinado e válido no XSD, lançamento contábil")
    void issuesInvoice() {
        String company = createCompany(accountant);
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        Response profile = accountant.post("/api/invoice-profiles", """
            {"name":"Venda Lucro Presumido %s","operationDescription":"Venda de mercadoria",
             "inStateOperationCode":"5102","interstateOperationCode":"6102",
             "icms":{"taxSituation":"00","inStateRate":18,"interstateRate":12},
             "pis":{"taxSituation":"01","rate":0.65},"cofins":{"taxSituation":"01","rate":3.00},
             "additionalInformation":"Teste E2E"}
            """.formatted(suffix));
        assertThat(profile.status()).as(profile.body().toString()).isEqualTo(201);

        Response config = accountant.put("/api/companies/" + company + "/invoice-settings", """
            {"defaultProfileId":"%s","stateRegistration":"123456789012","series":1,"environment":"PRODUCTION",
             "address":{"street":"Rua XV de Novembro","number":"100","district":"Centro","city":"Tatuí","postalCode":"18270000"}}
            """.formatted(profile.json().get("id").asString()));
        assertThat(config.status()).as(config.body().toString()).isEqualTo(200);

        // O contador só informa destinatário e itens.
        Response invoice = accountant.post("/api/companies/" + company + "/invoices", """
            {"recipient":{"taxId":"11.444.777/0001-61","name":"Atacado Curitiba LTDA",
               "address":{"street":"Av. Sete de Setembro","number":"200","district":"Centro",
                           "cityCode":4106902,"city":"Curitiba","state":"PR","postalCode":"80010000"}},
             "items":[{"code":"ARZ-01","description":"Arroz tipo 1 5kg","commodityCode":"10063021","quantity":2,"unitPrice":600}]}
            """);
        assertThat(invoice.status()).as(invoice.body().toString()).isEqualTo(201);
        assertThat(invoice.json().get("status").asString()).isEqualTo("AUTHORIZED");
        assertThat(invoice.json().get("number").asInt()).isEqualTo(1);
        // Com a cobrança valendo, CBS e IBS somam ao preço em vez de ficar dentro dele.
        assertThat(dec(invoice.json(), "totalAmount"))
            .isEqualByComparingTo(new BigDecimal("1200.00").add(dec(invoice.json(), "cbs")).add(dec(invoice.json(), "ibs")));

        String xml = accountant.getText("/api/invoices/" + invoice.json().get("id").asString() + "/xml");
        assertThat(xml).contains("<cStat>100</cStat>", "<pICMS>12.00</pICMS>",
            // Cliente do Paraná sem inscrição estadual: CFOP de venda a não contribuinte, e a diferença
            // até os 19,5% de lá também é paga pelo vendedor.
            "<CFOP>6108</CFOP>",
            "<pICMSUFDest>19.50</pICMSUFDest>", "<vICMSUFDest>90.00</vICMSUFDest>",
            "<vCBS>" + dec(invoice.json(), "cbs").setScale(2) + "</vCBS>", "<infCpl>Teste E2E</infCpl>");
        assertThat(new dev.azbito.razao.invoicing.internal.nfe.SchemaValidator().validateAuthorized(xml)).isEmpty();

        // Em produção (aqui, com a SEFAZ simulada) a nota entra no fiscal como saída e vira lançamento.
        Response document = accountant.get("/api/documents/" + invoice.json().get("taxDocumentId").asString());
        assertThat(document.json().get("type").asString()).isEqualTo("SALE");
        String period = invoice.json().get("period").asString();
        var month = java.time.YearMonth.parse(period);
        await().atMost(WAIT).untilAsserted(() -> assertThat(total("/api/companies/" + company
                + "/journal-entries?from=" + month.atDay(1) + "&to=" + month.atEndOfMonth()))
            .isEqualTo(1));

        // Auditor consulta, mas não emite.
        assertThat(auditor.get("/api/companies/" + company + "/invoices?period=" + period).json().get("total").asInt())
            .isEqualTo(1);
        assertThat(auditor.post("/api/companies/" + company + "/invoices", "{}").status()).isEqualTo(403);
    }

    // ------------------------------------------------------------------ helpers

    private static JsonNode taxPeriod(String company) {
        Response r = accountant.get("/api/companies/" + company + "/tax-periods/" + PERIOD);
        assertThat(r.status()).as(r.body().toString()).isEqualTo(200);
        return r.json();
    }

    /** Quantos registros a lista paginada tem ao todo. */
    private static int total(String url) {
        Response r = accountant.get(url);
        assertThat(r.status()).as(r.body().toString()).isEqualTo(200);
        return r.json().get("total").asInt();
    }

    private static String createCompany(ApiClient client) {
        Response r = client.post("/api/companies", newCompany(randomTaxId()));
        assertThat(r.status()).as(r.body().toString()).isEqualTo(201);
        return r.json().get("id").asString();
    }

    private static String newCompany(String taxId) {
        return """
            {"taxId":"%s","legalName":"Empresa E2E %s","state":"SP","cityCode":3554003,"regime":"REGULAR"}
            """.formatted(taxId, UUID.randomUUID().toString().substring(0, 8));
    }

    private static BigDecimal dec(JsonNode node, String field) {
        return node.get(field).decimalValue();
    }

    private static BigDecimal balance(JsonNode trialBalance, String account) {
        for (JsonNode line : trialBalance.get("accounts")) {
            if (account.equals(line.get("account").asString())) {
                return line.get("closingBalance").decimalValue();
            }
        }
        return BigDecimal.ZERO;
    }

    private static List<String> readTopic(String topic, String key, int expected) {
        var props = Map.<String, Object>of(
            ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, ApiClient.KAFKA,
            ConsumerConfig.GROUP_ID_CONFIG, "e2e-" + UUID.randomUUID(),
            ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
            ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
            ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        var amounts = new ArrayList<String>();
        try (var consumer = new KafkaConsumer<String, String>(props)) {
            consumer.subscribe(List.of(topic));
            await().atMost(WAIT).until(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(r -> {
                    if (key.equals(r.key())) {
                        amounts.add(r.value());
                    }
                });
                return amounts.size() >= expected;
            });
        }
        return amounts;
    }
}
