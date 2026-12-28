package dev.azbito.razao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

/** Emissão e cancelamento da NFS-e pelo sistema nacional, que aqui responde, recusa, cai e perde respostas. */
class ServiceInvoiceIT extends IntegrationTest {

    private static final String SOFTWARE = """
        {"name":"Desenvolvimento","serviceListCode":"010101","serviceCode":"115021000","operationIndicator":"100301",
         "issRate":5,"activityCode":"09","description":"Desenvolvimento de sistema de gestão"}""";
    private static final String CUSTOMER = """
        "customer":{"taxId":"11.444.777/0001-61","name":"Atacado Curitiba LTDA","email":"fiscal@example.com","phone":"4133334444",
          "address":{"street":"Av. Sete de Setembro","number":"200","district":"Centro","cityCode":4106902,"postalCode":"80010000"}}""";

    private String profile;

    private String ready(String environment, String regime, String extra) throws Exception {
        String company = company("11222333000181", regime);
        profile = create("/api/service-profiles", SOFTWARE).get("id").asString();
        read(send(HttpMethod.PUT, settings(company), "{\"environment\":\"%s\"%s}".formatted(environment, extra)).andExpect(status().isOk()));
        return company;
    }

    private String ready() throws Exception {
        return ready("PRODUCTION", "REGULAR", "");
    }

    private static String settings(String company) {
        return "/api/companies/" + company + "/service-settings";
    }

    private static String invoices(String company) {
        return "/api/companies/" + company + "/service-invoices";
    }

    private String order(String amount, String extra) {
        return "{\"profileId\":\"%s\",\"amount\":%s,%s%s}".formatted(profile, amount, CUSTOMER, extra);
    }

    private JsonNode issue(String company, int status, String extra) throws Exception {
        return read(send(HttpMethod.POST, invoices(company), order("10000", extra)).andExpect(status().is(status)));
    }

    /** A NFS-e também grava o documento fiscal, de outra área. */
    @Test
    void attendantIssuesAndCancelsServiceInvoices() throws Exception {
        String company = ready();
        var attendant = member("Lia Atendente", "Atendente", "11222333");

        JsonNode issued = read(send(attendant, HttpMethod.POST, invoices(company), order("100", "")).andExpect(status().isCreated()));
        send(attendant, HttpMethod.POST, cancellation(issued), REASON).andExpect(status().is2xxSuccessful());
    }

    private JsonNode find(JsonNode invoice) throws Exception {
        return fetch("/api/service-invoices/" + invoice.get("id").asString());
    }

    private String xml(JsonNode invoice, String path) throws Exception {
        return mvc.perform(get("/api/service-invoices/" + invoice.get("id").asString() + path).with(accountant(tenant)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static String cancellation(JsonNode invoice) {
        return "/api/service-invoices/" + invoice.get("id").asString() + "/cancellation";
    }

    private static final String REASON = "{\"cause\":\"NOT_PROVIDED\",\"reason\":\"O cliente desistiu do serviço\"}";

    private JsonNode importXml(String company, String xml) throws Exception {
        return read(mvc.perform(multipart("/api/companies/" + company + "/documents/import")
            .file(new MockMultipartFile("files", "nota.xml", "text/xml", xml.getBytes(StandardCharsets.UTF_8)))
            .with(accountant(tenant))).andExpect(status().isOk()));
    }

    // ------------------------------------------------------------------ emissão

    /** ISS de 5% sobre 10.000; CBS e IBS sobre 9.500, por fora; o cliente paga 10.997,50. */
    @Test
    void anAuthorizedInvoiceReachesTheBooks() throws Exception {
        String company = ready();
        JsonNode preview = create(invoices(company) + "/preview", order("10000", ""));
        amount(preview, "iss", "500.00");
        amount(preview, "cbs", "988.00");
        amount(preview, "netAmount", "10997.50");
        assertThat(preview.get("reformCollected").asBoolean()).isTrue();
        assertThat(SEFIN.issues).as("a prévia não envia nada").hasValue(0);

        JsonNode invoice = issue(company, 201, "");
        assertThat(invoice.get("status").asString()).isEqualTo("AUTHORIZED");
        assertThat(invoice.get("accessKey").asString()).hasSize(50);
        amount(invoice, "iss", "500.00");
        amount(invoice, "cbs", "988.00");
        amount(invoice, "ibs", "9.50");
        amount(invoice, "netAmount", "10997.50");
        assertThat(xml(invoice, "/xml")).contains("<NFSe", "Atacado Curitiba LTDA");

        JsonNode document = fetch("/api/documents/" + invoice.get("taxDocumentId").asString());
        assertThat(document.get("model").asString()).isEqualTo("91");
        assertThat(document.get("type").asString()).isEqualTo("SALE");
        assertThat(document.get("source").asString()).isEqualTo("ISSUED");
        amount(document, "iss", "500.00");
        amount(document, "totalAmount", "10997.50");

        awaitEntries(company, "2027-04", 1);
        assertThat(balance(company, "2027-04", "1.1.2.01")).as("clientes").isEqualByComparingTo("10997.50");
        assertThat(balance(company, "2027-04", "3.2.1.05")).as("ISS sobre serviços").isEqualByComparingTo("500");
        assertThat(balance(company, "2027-04", "2.1.3.10")).as("ISS a recolher").isEqualByComparingTo("500");
        assertThat(balance(company, "2027-04", "2.1.3.01")).as("CBS a recolher").isEqualByComparingTo("988");
        amount(fetch(period(company, "2027-04")), "cbsPayable", "988.00");
    }

    /** O que o cliente retém não é recebível: ISS vira despesa paga; IRRF, INSS e contribuições, crédito a compensar. */
    @Test
    void withheldTaxesReduceWhatTheCustomerPays() throws Exception {
        String company = ready();
        JsonNode invoice = issue(company, 201, """
            ,"discount":500,"issWithheld":true,"contributions":441.75,"socialSecurity":1045,"incomeTax":142.5""");
        amount(invoice, "iss", "475.00");
        amount(invoice, "withheld", "2104.25");
        amount(invoice, "netAmount", "8343.37"); // 9500 - 2104,25 + 938,60 + 9,02
        JsonNode document = fetch("/api/documents/" + invoice.get("taxDocumentId").asString());
        amount(document, "issWithheld", "475.00");
        amount(document, "federalWithheld", "1629.25");
        amount(document, "payableAmount", "8343.37");

        awaitEntries(company, "2027-04", 1);
        assertThat(balance(company, "2027-04", "1.1.2.01")).isEqualByComparingTo("8343.37");
        assertThat(balance(company, "2027-04", "1.1.4.08")).as("federais a compensar").isEqualByComparingTo("1629.25");
        assertThat(balance(company, "2027-04", "3.2.1.05")).as("o ISS retido continua sendo custo da venda").isEqualByComparingTo("475");
        assertThat(balance(company, "2027-04", "2.1.3.10")).as("quem recolhe é o cliente").isEqualByComparingTo("0");
    }

    /** A alíquota que vale é a do município (5% no simulador): o cadastro com 3% é só previsão, e dá para ver a diferença. */
    @Test
    void theCityRateWinsAndTheForecastIsKept() throws Exception {
        String company = ready();
        profile = create("/api/service-profiles", SOFTWARE.replace("Desenvolvimento\"", "Com 3%\"").replace("\"issRate\":5", "\"issRate\":3")).get("id").asString();
        JsonNode invoice = issue(company, 201, "");
        amount(invoice, "expectedIss", "300.00");
        amount(invoice, "iss", "500.00");
        amount(fetch("/api/documents/" + invoice.get("taxDocumentId").asString()), "iss", "500.00");
    }

    @Test
    void aTestInvoiceHasNoFiscalEffect() throws Exception {
        String company = ready("TEST", "REGULAR", "");
        JsonNode invoice = issue(company, 201, "");
        assertThat(invoice.get("status").asString()).isEqualTo("AUTHORIZED");
        assertThat(invoice.path("taxDocumentId").isMissingNode()).isTrue();
        assertThat(fetch("/api/companies/" + company + "/documents?period=2027-04").get("total").asInt()).isZero();
        try (var pdf = Loader.loadPDF(mvc.perform(get("/api/service-invoices/" + invoice.get("id").asString() + "/danfse")
            .with(accountant(tenant))).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray())) {
            assertThat(new PDFTextStripper().getText(pdf)).contains("SEM VALIDADE JURÍDICA", invoice.get("accessKey").asString());
        }
    }

    /** Em janeiro e fevereiro de 2027 CBS e IBS saem na nota, mas ninguém paga. Vale a data do serviço, não a da emissão. */
    @Test
    void beforeTheCollectionTheCustomerPaysOnlyTheService() throws Exception {
        String company = ready();
        CLOCK.set(OffsetDateTime.parse("2027-03-02T09:00:00-03:00"));
        JsonNode invoice = issue(company, 201, ",\"competence\":\"2027-02-26\"");
        assertThat(invoice.get("period").asString()).isEqualTo("2027-02");
        amount(invoice, "cbs", "988.00");
        amount(invoice, "netAmount", "10000.00");
        amount(fetch("/api/documents/" + invoice.get("taxDocumentId").asString()), "totalAmount", "10000.00");
        awaitEntries(company, "2027-02", 1);
        assertThat(balance(company, "2027-02", "1.1.2.01")).isEqualByComparingTo("10000");
        assertThat(balance(company, "2027-02", "2.1.3.01")).isEqualByComparingTo("0");
        assertThat(fetch(invoices(company) + "?period=2027-02").get("total").asInt()).isEqualTo(1);
        assertThat(fetch(invoices(company) + "?period=2027-03").get("total").asInt()).isZero();
    }

    // ------------------------------------------------------------------ sem resposta e recusa

    @Test
    void aLostReplyDoesNotIssueTwice() throws Exception {
        String company = ready();
        SEFIN.loseReply();
        JsonNode invoice = issue(company, 202, "");
        assertThat(invoice.get("status").asString()).isEqualTo("PENDING");
        assertThat(invoice.path("number").isMissingNode()).isTrue();
        refused(422, "NFS-016", HttpMethod.GET, "/api/service-invoices/" + invoice.get("id").asString() + "/danfse", null);
        refused(422, "NFS-007", HttpMethod.POST, cancellation(invoice), REASON);

        CLOCK.set(OffsetDateTime.parse("2027-05-03T09:00:00-03:00"));
        refused(422, "APU-008", HttpMethod.POST, period(company, "2027-04") + "/close", null);
        CLOCK.set(APRIL_15);

        runWork("SERVICE_INVOICE_AUTHORIZATION");
        assertThat(find(invoice).get("status").asString()).isEqualTo("AUTHORIZED");
        assertThat(SEFIN.issues).as("perguntou em vez de mandar de novo").hasValue(1);
        assertThat(fetch("/api/companies/" + company + "/documents?period=2027-04").get("total").asInt()).isEqualTo(1);
        runWork("SERVICE_INVOICE_AUTHORIZATION");
        assertThat(fetch("/api/companies/" + company + "/documents?period=2027-04").get("total").asInt()).isEqualTo(1);
    }

    @Test
    void whatNeverArrivedIsSentAgain() throws Exception {
        String company = ready();
        SEFIN.down();
        JsonNode invoice = issue(company, 202, "");
        runWork("SERVICE_INVOICE_AUTHORIZATION");
        assertThat(find(invoice).get("status").asString()).isEqualTo("AUTHORIZED");
        assertThat(SEFIN.issues).hasValue(2);
    }

    /** A nota existe lá e a resposta veio ilegível: aqui ela fica aguardando, e não como "não emitida". */
    @Test
    void anUnreadableReplyIsNotAFailure() throws Exception {
        String company = ready();
        SEFIN.garble();
        JsonNode invoice = issue(company, 202, "");
        assertThat(invoice.get("status").asString()).isEqualTo("PENDING");
        runWork("SERVICE_INVOICE_AUTHORIZATION");
        assertThat(find(invoice).get("status").asString()).isEqualTo("AUTHORIZED");
        assertThat(SEFIN.issues).hasValue(1);
    }

    @Test
    void aRefusalSaysWhyAndNeverReusesTheNumber() throws Exception {
        String company = ready();
        SEFIN.refuse("E0312", "Serviço não administrado pelo município");
        JsonNode error = refused(422, "NFS-005", HttpMethod.POST, invoices(company), order("10000", ""));
        assertThat(error.get("detail").asString()).contains("E0312", "não administrado");
        JsonNode rejected = fetch("/api/service-invoices/" + error.get("details").get(0).get("invoiceId").asString());
        assertThat(rejected.get("status").asString()).isEqualTo("REJECTED");
        assertThat(rejected.get("declarationNumber").asLong()).isEqualTo(1);
        assertThat(issue(company, 201, "").get("declarationNumber").asLong()).isEqualTo(2);
        assertThat(fetch(invoices(company) + "?period=2027-04&status=REJECTED").get("total").asInt()).isEqualTo(1);
    }

    @Test
    void simultaneousInvoicesTakeDifferentNumbers() throws Exception {
        String company = ready();
        try (var pool = Executors.newFixedThreadPool(5)) {
            var calls = IntStream.range(0, 5).<Callable<Long>>mapToObj(_ -> () -> issue(company, 201, "").get("declarationNumber").asLong()).toList();
            var numbers = pool.invokeAll(calls).stream().map(f -> {
                try {
                    return f.get();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }).toList();
            assertThat(numbers).containsExactlyInAnyOrder(1L, 2L, 3L, 4L, 5L);
        }
    }

    // ------------------------------------------------------------------ cancelamento

    @Test
    void cancellingRemovesTheSaleFromTheMonth() throws Exception {
        String company = ready();
        JsonNode invoice = issue(company, 201, "");
        awaitEntries(company, "2027-04", 1);
        refused(422, "FIS-014", HttpMethod.POST, "/api/documents/" + invoice.get("taxDocumentId").asString() + "/cancellation",
            "{\"reason\":\"tentativa pelo lugar errado\"}");

        JsonNode cancelled = create(cancellation(invoice), REASON);
        assertThat(cancelled.get("status").asString()).isEqualTo("CANCELLED");
        assertThat(cancelled.get("cancelReason").asString()).isEqualTo("O cliente desistiu do serviço");
        assertThat(xml(invoice, "/cancellation/xml")).contains("<evento", "e101101");
        assertThat(fetch("/api/documents/" + invoice.get("taxDocumentId").asString()).get("status").asString()).isEqualTo("CANCELLED");
        awaitEntries(company, "2027-04", 2);
        assertThat(balance(company, "2027-04", "1.1.2.01")).isEqualByComparingTo("0");
        assertThat(balance(company, "2027-04", "2.1.3.10")).isEqualByComparingTo("0");
        amount(fetch(period(company, "2027-04")), "cbsPayable", "0.00");
        refused(422, "NFS-007", HttpMethod.POST, cancellation(invoice), REASON);
    }

    @Test
    void theSaleStaysUntilTheCancellationIsConfirmed() throws Exception {
        String company = ready();
        JsonNode invoice = issue(company, 201, "");
        SEFIN.loseReply();
        assertThat(read(send(HttpMethod.POST, cancellation(invoice), REASON).andExpect(status().isAccepted())).get("status").asString())
            .isEqualTo("CANCELLING");
        assertThat(fetch("/api/documents/" + invoice.get("taxDocumentId").asString()).get("status").asString()).isEqualTo("ACTIVE");
        runWork("SERVICE_INVOICE_CANCELLATION");
        assertThat(find(invoice).get("status").asString()).isEqualTo("CANCELLED");
        assertThat(SEFIN.cancellations).hasValue(1);
        assertThat(fetch("/api/documents/" + invoice.get("taxDocumentId").asString()).get("status").asString()).isEqualTo("CANCELLED");
    }

    @Test
    void aRefusedCancellationKeepsTheInvoice() throws Exception {
        String company = ready();
        JsonNode invoice = issue(company, 201, "");
        SEFIN.refuse("E0822", "O prazo para o cancelamento da NFS-e expirou");
        JsonNode error = refused(422, "NFS-006", HttpMethod.POST, cancellation(invoice), REASON);
        assertThat(error.get("detail").asString()).contains("E0822", "prazo");
        JsonNode now = find(invoice);
        assertThat(now.get("status").asString()).isEqualTo("AUTHORIZED");
        assertThat(now.get("statusReason").asString()).contains("prazo");
        assertThat(create(cancellation(invoice), REASON).get("status").asString()).as("dá para pedir de novo").isEqualTo("CANCELLED");
    }

    /** Mês fechado não muda: o pedido nem sai daqui, porque no sistema nacional não teria volta. */
    @Test
    void anInvoiceOfAClosedMonthIsNotCancelled() throws Exception {
        String company = ready();
        CLOCK.set(OffsetDateTime.parse("2027-03-20T10:00:00-03:00"));
        JsonNode invoice = issue(company, 201, "");
        CLOCK.set(APRIL_15);
        close(company, "2027-03");
        refused(422, "APU-004", HttpMethod.POST, cancellation(invoice), REASON);
        assertThat(SEFIN.cancellations).hasValue(0);
        refused(422, "APU-004", HttpMethod.POST, invoices(company), order("10000", ",\"competence\":\"2027-03-31\""));
        assertThat(SEFIN.issues).hasValue(1);
    }

    // ------------------------------------------------------------------ Simples Nacional

    @Test
    void theSimplesPaysTheServiceInTheMonthlyBill() throws Exception {
        String company = ready("PRODUCTION", "SIMPLIFIED", "");
        refused(422, "FIS-019", HttpMethod.POST, invoices(company), order("10000", ""));
        read(send(HttpMethod.PUT, "/api/companies/" + company + "/simplified-rates/2027-04",
            "{\"rates\":[{\"activityCode\":\"09\",\"totalRate\":6,\"cbsRate\":0.9,\"ibsRate\":0.05}]}").andExpect(status().isOk()));

        JsonNode plain = issue(company, 201, "");
        amount(plain, "iss", "0.00");
        amount(plain, "netAmount", "10000.00");
        assertThat(xml(plain, "/xml")).contains("<pTotTribSN>6.00</pTotTribSN>", "<opSimpNac>3</opSimpNac>");
        JsonNode withheld = issue(company, 201, ",\"issWithheld\":true");
        amount(withheld, "iss", "500.00");
        amount(withheld, "netAmount", "9500.00");
        amount(fetch(period(company, "2027-04")), "simplifiedTax", "1200.00"); // 20.000 x 6%
        awaitEntries(company, "2027-04", 2);
        assertThat(balance(company, "2027-04", "1.1.2.01")).isEqualByComparingTo("19500");
        assertThat(balance(company, "2027-04", "2.1.3.10")).isEqualByComparingTo("0");
    }

    @Test
    void theMicroEntrepreneurPaysAFixedBill() throws Exception {
        String company = ready("PRODUCTION", "SIMPLIFIED", ",\"microEntrepreneur\":true");
        refused(422, "NFS-013", HttpMethod.POST, invoices(company), order("150", ",\"issWithheld\":true"));
        JsonNode invoice = read(send(HttpMethod.POST, invoices(company), order("150", "")).andExpect(status().isCreated()));
        amount(invoice, "netAmount", "150.00");
        assertThat(xml(invoice, "/xml")).contains("<opSimpNac>2</opSimpNac>", "<indTotTrib>0</indTotTrib>");
        amount(fetch(period(company, "2027-04")), "simplifiedTax", "0.00");
    }

    // ------------------------------------------------------------------ importação

    /** A mesma nota do lado de quem contratou: despesa, crédito a confirmar e o ISS retido a recolher. */
    @Test
    void theCustomerImportsTheInvoiceAsAPurchase() throws Exception {
        String provider = ready();
        JsonNode invoice = issue(provider, 201, ",\"issWithheld\":true,\"incomeTax\":150");
        String xml = xml(invoice, "/xml");
        String customer = company("11444777000161");

        JsonNode line = importXml(customer, xml).get("files").get(0);
        assertThat(line.get("outcome").asString()).as(line.toString()).isEqualTo("REGISTERED");
        JsonNode purchase = fetch("/api/documents/" + line.get("document").get("id").asString());
        assertThat(purchase.get("type").asString()).isEqualTo("PURCHASE");
        amount(purchase, "iss", "500.00");
        amount(purchase, "payableAmount", "10347.50"); // 10.997,50 - 500 - 150
        assertThat(purchase.get("items").get(0).get("serviceListCode").asString()).isEqualTo("010101");
        assertThat(purchase.get("credit").get("status").asString()).isEqualTo("PENDING");
        awaitEntries(customer, "2027-04", 1);
        assertThat(balance(customer, "2027-04", "2.1.3.11")).as("ISS retido a recolher").isEqualByComparingTo("500");
        assertThat(balance(customer, "2027-04", "2.1.3.12")).as("IRRF retido a recolher").isEqualByComparingTo("150");

        assertThat(importXml(customer, xml).get("duplicates").asInt()).isEqualTo(1);
        assertThat(importXml(provider, xml).get("duplicates").asInt()).as("quem emitiu já tem a nota").isEqualTo(1);
        assertThat(importXml(customer, xml.replace("<vLiq>9350.00", "<vLiq>350.00")).get("files").get(0).get("code").asString())
            .as("valor mudado depois da assinatura").isEqualTo("FIS-024");

        create(cancellation(invoice), REASON);
        assertThat(importXml(customer, xml(invoice, "/cancellation/xml")).get("cancelled").asInt()).isEqualTo(1);
        assertThat(fetch("/api/documents/" + purchase.get("id").asString()).get("status").asString()).isEqualTo("CANCELLED");
    }

    /** Sem os valores do Simples na nota, não há crédito a aproveitar. */
    @Test
    void aSimplesProviderGivesNoCreditWithoutTheAmounts() throws Exception {
        String provider = ready("PRODUCTION", "SIMPLIFIED", ",\"microEntrepreneur\":true");
        JsonNode invoice = issue(provider, 201, "");
        String customer = company("11444777000161");
        JsonNode purchase = importXml(customer, xml(invoice, "/xml")).get("files").get(0).get("document");
        amount(purchase, "cbs", "0.00");
        amount(purchase, "totalAmount", "10000.00");
    }

    @Test
    void refusesATestInvoiceAndTheDeclarationAlone() throws Exception {
        String provider = ready("TEST", "REGULAR", "");
        JsonNode invoice = issue(provider, 201, "");
        String customer = company("11444777000161");
        assertThat(importXml(customer, xml(invoice, "/xml")).get("files").get(0).get("code").asString()).isEqualTo("FIS-022");
        SEFIN.down();
        JsonNode pending = issue(provider, 202, "");
        assertThat(importXml(customer, xml(pending, "/xml")).get("files").get(0).get("code").asString()).isEqualTo("FIS-023");
    }

    // ------------------------------------------------------------------ conferências

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', quoteCharacter = '~', textBlock = """
        serviço futuro            | NFS-011 | competence                | ,"competence":"2027-04-16"
        desconto do valor todo    | NFS-012 | amount                    | ,"discount":10000
        retenções maiores que ele | NFS-012 | amount                    | ,"incomeTax":9600,"issWithheld":true
        município inexistente     | NFS-008 | placeCityCode             | ,"placeCityCode":9999999
        """)
    void pointsToTheWrongField(String name, String code, String field, String extra) throws Exception {
        String company = ready();
        JsonNode error = refused(422, code, HttpMethod.POST, invoices(company), order("10000", extra));
        assertThat(error.get("errors").get(0).get("field").asString()).isEqualTo(field);
        assertThat(SEFIN.issues).hasValue(0);
    }

    @Test
    void theCustomerIsSomeoneElse() throws Exception {
        String company = ready();
        refused(422, "NFS-010", HttpMethod.POST, invoices(company), order("100", "").replace("11.444.777/0001-61", "11222333000181"));
        refused(422, "EMI-006", HttpMethod.POST, invoices(company), order("100", "").replace("11.444.777/0001-61", "11.444.777/0001-62"));
    }

    @Test
    void theCompanyNeedsItsServiceData() throws Exception {
        String company = company("11222333000181");
        profile = create("/api/service-profiles", SOFTWARE).get("id").asString();
        refused(404, "NFS-003", HttpMethod.GET, settings(company), null);
        refused(422, "NFS-002", HttpMethod.POST, invoices(company), order("100", ""));
    }

    @Test
    void theNumberNeverGoesBack() throws Exception {
        String company = ready("PRODUCTION", "REGULAR", ",\"nextNumber\":500");
        assertThat(issue(company, 201, "").get("declarationNumber").asLong()).isEqualTo(500);
        refused(422, "NFS-014", HttpMethod.PUT, settings(company), "{\"environment\":\"PRODUCTION\",\"nextNumber\":500}");
        JsonNode test = read(send(HttpMethod.PUT, settings(company), "{\"environment\":\"TEST\"}"));
        assertThat(test.get("nextNumber").asLong()).as("teste tem a sua numeração").isEqualTo(1);
        JsonNode back = read(send(HttpMethod.PUT, settings(company), "{\"environment\":\"PRODUCTION\"}"));
        assertThat(back.get("nextNumber").asLong()).isEqualTo(501);
    }

    // ------------------------------------------------------------------ serviços

    @Test
    void theCatalogGuidesTheServiceRecord() throws Exception {
        JsonNode found = fetch("/api/service-catalog?search=analise e desenvolvimento");
        assertThat(found.get(0).get("code").asString()).isEqualTo("010101");
        assertThat(fetch("/api/service-catalog?search=01.01").get(0).get("code").asString()).isEqualTo("010101");
        JsonNode detail = fetch("/api/service-catalog/010101");
        assertThat(detail.get("serviceCodes").size()).isPositive();
        assertThat(detail.get("activities").get(0).asString()).isEqualTo("09");
        refused(404, "NFS-004", HttpMethod.GET, "/api/service-catalog/999999", null);
        assertThat(fetch("/api/cities?search=tatui").get(0).get("code").asInt()).isEqualTo(3554003);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
        fora da lista nacional   | 010101    | 999999    | NFS-008 | serviceListCode
        pede dados da obra       | 010101    | 070201    | NFS-009 | serviceListCode
        NBS inexistente          | 115021000 | 999999999 | NFS-008 | serviceCode
        pede dados do imóvel     | 100301    | 020101    | NFS-009 | operationIndicator
        """)
    void refusesCodesTheNationalSystemWouldRefuse(String name, String right, String wrong, String code, String field) throws Exception {
        JsonNode error = refused(422, code, HttpMethod.POST, "/api/service-profiles", SOFTWARE.replace(right, wrong));
        assertThat(error.get("errors").get(0).get("field").asString()).isEqualTo(field);
    }

    @Test
    void aServiceIsEditedAndRemovedWithoutTouchingTheInvoices() throws Exception {
        String company = ready();
        JsonNode invoice = issue(company, 201, "");
        refused(409, "NFS-017", HttpMethod.POST, "/api/service-profiles", SOFTWARE);
        JsonNode changed = read(send(HttpMethod.PUT, "/api/service-profiles/" + profile,
            SOFTWARE.replace("\"Desenvolvimento\"", "\"Software\"")).andExpect(status().isOk()));
        assertThat(changed.get("name").asString()).isEqualTo("Software");
        assertThat(changed.get("serviceListName").asString()).contains("Análise e desenvolvimento");
        send(HttpMethod.DELETE, "/api/service-profiles/" + profile, null).andExpect(status().isNoContent());
        assertThat(fetch("/api/service-profiles").size()).isZero();
        assertThat(find(invoice).get("description").asString()).isEqualTo("Desenvolvimento de sistema de gestão");
    }

    // ------------------------------------------------------------------ isolamento e proteção

    @Test
    void anotherOfficeSeesNothing() throws Exception {
        String company = ready();
        JsonNode invoice = issue(company, 201, "");
        var stranger = accountant(UUID.randomUUID());
        for (String url : new String[] {"/api/service-invoices/" + invoice.get("id").asString(), "/api/service-profiles/" + profile,
            "/api/service-invoices/" + invoice.get("id").asString() + "/xml", invoices(company) + "?period=2027-04", settings(company)}) {
            send(stranger, HttpMethod.GET, url, null).andExpect(status().isNotFound());
        }
        send(stranger, HttpMethod.POST, cancellation(invoice), REASON).andExpect(status().isNotFound());
        var auditor = member("Bia Auditora", "Auditor");
        send(auditor, HttpMethod.GET, "/api/service-invoices/" + invoice.get("id").asString(), null).andExpect(status().isOk());
        send(auditor, HttpMethod.POST, invoices(company), order("100", "")).andExpect(status().isForbidden());
        send(auditor, HttpMethod.POST, cancellation(invoice), REASON).andExpect(status().isForbidden());
    }

    /** Nem com acesso direto ao banco a aplicação muda uma nota autorizada. */
    @Test
    void theDatabaseProtectsAnAuthorizedInvoice() throws Exception {
        String company = ready();
        String id = issue(company, 201, "").get("id").asString();
        for (String change : new String[] {"amount = 1", "xml = 'x'", "net_amount = 0", "access_key = '1'", "status = 'PENDING'",
            "status = 'REJECTED'"}) {
            assertThat(tryChange(id, change)).as(change).isFalse();
        }
        create("/api/service-invoices/" + id + "/cancellation", REASON);
        assertThat(tryChange(id, "status = 'AUTHORIZED'")).as("cancelada não volta").isFalse();
    }

    private boolean tryChange(String id, String change) throws SQLException {
        try (var db = asApplication(); var statement = db.createStatement()) {
            statement.execute("select set_config('app.tenant_id', '" + tenant + "', false), set_config('app.system', 'on', false)");
            assertThat(statement.executeQuery("select 1 from service_invoice where id = '" + id + "'").next()).as("a linha é visível").isTrue();
            try {
                return statement.executeUpdate("update service_invoice set " + change + " where id = '" + id + "'") > 0;
            } catch (SQLException e) {
                return false;
            }
        }
    }
}
