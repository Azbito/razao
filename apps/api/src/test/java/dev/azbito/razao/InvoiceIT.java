package dev.azbito.razao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.List;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import dev.azbito.razao.invoicing.internal.nfe.DigitalCertificate;
import dev.azbito.razao.invoicing.internal.nfe.SchemaValidator;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockPart;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

/** Emissão, cancelamento e correção da NF-e, com a SEFAZ respondendo, caindo e perdendo respostas. */
class InvoiceIT extends IntegrationTest {

    private static final String TAXPAYER = ",\"stateRegistration\":\"9012345678\"";
    private static final SchemaValidator SCHEMA = new SchemaValidator();

    private String profile(String icms, String contribution) throws Exception {
        return create("/api/invoice-profiles", """
            {"name":"Venda","officeDefault":true,"operationDescription":"Venda de mercadoria",
             "inStateOperationCode":"5102","interstateOperationCode":"6102","icms":%s,"pis":%s,"cofins":%s}
            """.formatted(icms, contribution, contribution)).get("id").asString();
    }

    private String ready(String environment) throws Exception {
        String company = company("11222333000181");
        profile("{\"taxSituation\":\"00\",\"inStateRate\":18}", "{\"taxSituation\":\"01\",\"rate\":0.65}");
        settings(company, environment, "");
        return company;
    }

    private JsonNode settings(String company, String environment, String extra) throws Exception {
        return read(settingsRequest(company, environment, extra).andExpect(status().isOk()));
    }

    private ResultActions settingsRequest(String company, String environment, String extra) throws Exception {
        return send(HttpMethod.PUT, "/api/companies/" + company + "/invoice-settings", """
            {"stateRegistration":"123456789012","environment":"%s",
             "address":{"street":"Rua XV de Novembro","number":"100","district":"Centro","city":"Tatuí","postalCode":"18270000"}%s}
            """.formatted(environment, extra));
    }

    private static String invoices(String company) {
        return "/api/companies/" + company + "/invoices";
    }

    /** Venda para Curitiba: 2 x R$ 600,00. */
    private static String order(String taxId, String registration) {
        return """
            {"recipient":{"taxId":"%s","name":"Atacado Curitiba LTDA"%s,
               "address":{"street":"Av. Sete de Setembro","number":"200","district":"Centro",
                           "cityCode":4106902,"city":"Curitiba","state":"PR","postalCode":"80010000"}},
             "items":[{"code":"ARZ-01","description":"Arroz tipo 1 5kg","commodityCode":"10063021","quantity":2,"unitPrice":600}]}
            """.formatted(taxId, registration);
    }

    private static String order() {
        return order("11444777000161", TAXPAYER);
    }

    private JsonNode issue(String company, int status) throws Exception {
        return read(send(HttpMethod.POST, invoices(company), order()).andExpect(status().is(status)));
    }

    private JsonNode issue(String company) throws Exception {
        return issue(company, 201);
    }

    /** Emitir grava também o documento fiscal, de outra área: o RLS precisa deixar quem só emite. */
    @Test
    void attendantIssuesAndCancelsButDoesNotTypeDocuments() throws Exception {
        String company = ready("PRODUCTION");
        var attendant = member("Lia Atendente", "Atendente", "11222333");

        JsonNode issued = read(send(attendant, HttpMethod.POST, invoices(company), order()).andExpect(status().isCreated()));
        send(attendant, HttpMethod.POST, cancellation(issued), because("Cliente desistiu da compra"))
            .andExpect(status().is2xxSuccessful());

        send(attendant, HttpMethod.POST, "/api/companies/" + company + "/documents", sale("9", "10.00", "2027-04-10"))
            .andExpect(status().isForbidden());
        send(attendant, HttpMethod.GET, "/api/companies/" + company + "/audit", null).andExpect(status().isForbidden());
    }

    private JsonNode invoice(JsonNode invoice) throws Exception {
        return fetch("/api/invoices/" + invoice.get("id").asString());
    }

    private String xml(String url) throws Exception {
        return mvc.perform(get(url).with(accountant(tenant))).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static String cancellation(JsonNode invoice) {
        return "/api/invoices/" + invoice.get("id").asString() + "/cancellation";
    }

    private static String because(String reason) {
        return "{\"reason\":\"" + reason + "\"}";
    }

    @Test
    void productionInvoiceBecomesASaleAndCancellationUndoesIt() throws Exception {
        String company = ready("PRODUCTION");
        JsonNode issued = issue(company);

        assertThat(issued.get("status").asString()).isEqualTo("AUTHORIZED");
        assertThat(issued.get("number").asInt()).isEqualTo(1);
        // Base 1200 - 144 de ICMS = 1056; CBS 10,4% = 109,82; IBS 0,1% = 1,06.
        amount(issued, "cbs", "109.82");
        amount(issued, "ibs", "1.06");
        amount(issued, "totalAmount", "1310.88");
        String xml = xml("/api/invoices/" + issued.get("id").asString() + "/xml");
        assertThat(SCHEMA.validateAuthorized(xml)).isEmpty();
        assertThat(xml).contains("<vNFTot>1310.88</vNFTot>", "<cStat>100</cStat>", "<pICMS>12.00</pICMS>").doesNotContain("<PIS>");

        JsonNode document = fetch("/api/documents/" + issued.get("taxDocumentId").asString());
        assertThat(document.get("source").asString()).isEqualTo("ISSUED");
        amount(document, "icms", "144.00");
        amount(document, "totalAmount", "1310.88");
        assertThat(document.get("issuedAt").asString()).startsWith("2027-04-15T");
        awaitEntries(company, "2027-04", 1);

        JsonNode cancelled = create(cancellation(issued), because("Cliente desistiu da compra"));
        assertThat(cancelled.get("status").asString()).isEqualTo("CANCELLED");
        assertThat(cancelled.get("events").get(0).get("requestedBy").asString()).isEqualTo("Ana Contadora");
        assertThat(fetch("/api/documents/" + issued.get("taxDocumentId").asString()).get("status").asString()).isEqualTo("CANCELLED");
        awaitEntries(company, "2027-04", 2);
        amount(fetch(period(company, "2027-04")), "debitCbs", "0");
        assertThat(xml("/api/invoices/" + issued.get("id").asString() + "/events/"
            + cancelled.get("events").get(0).get("id").asString() + "/xml")).contains("<procEventoNFe", "<cStat>135</cStat>");

        refused(422, "EMI-012", HttpMethod.POST, cancellation(issued), because("Cliente desistiu da compra"));
    }

    @Test
    void homologationInvoiceNeverReachesTheBooks() throws Exception {
        String company = ready("TEST");
        JsonNode issued = issue(company);
        assertThat(issued.has("taxDocumentId")).isFalse();
        assertThat(fetch("/api/companies/" + company + "/documents?period=2027-04").get("total").asInt()).isZero();

        var pdf = mvc.perform(get("/api/invoices/" + issued.get("id").asString() + "/danfe").with(accountant(tenant)))
            .andExpect(status().isOk()).andReturn().getResponse();
        assertThat(pdf.getContentType()).isEqualTo("application/pdf");
        assertThat(new String(pdf.getContentAsByteArray(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    /** O pedido chegou, a resposta não: a nota não pode ser enviada de novo nem ficar esquecida. */
    @Test
    void lostReplyIsRecoveredWithoutIssuingTwice() throws Exception {
        String company = ready("PRODUCTION");
        CLOCK.set(OffsetDateTime.parse("2027-04-30T22:30:00-03:00")); // 1º de maio em UTC
        SEFAZ.loseReply();
        JsonNode waiting = issue(company, 202);
        assertThat(waiting.get("status").asString()).isEqualTo("PENDING");
        assertThat(waiting.get("period").asString()).isEqualTo("2027-04");

        close(company, "2027-03");
        CLOCK.set(OffsetDateTime.parse("2027-05-03T09:00:00-03:00"));
        refused(422, "APU-008", HttpMethod.POST, period(company, "2027-04") + "/close", null);

        runWork();
        JsonNode recovered = invoice(waiting);
        assertThat(recovered.get("status").asString()).isEqualTo("AUTHORIZED");
        assertThat(recovered.get("accessKey")).isEqualTo(waiting.get("accessKey"));
        assertThat(SEFAZ.authorizations).as("envios à SEFAZ").hasValue(1);
        assertThat(SCHEMA.validateAuthorized(xml("/api/invoices/" + waiting.get("id").asString() + "/xml"))).isEmpty();
        assertThat(fetch("/api/documents/" + recovered.get("taxDocumentId").asString()).get("period").asString())
            .as("emitida às 22h30 do dia 30: continua em abril").isEqualTo("2027-04");

        runWork(); // nada mais a fazer
        assertThat(fetch("/api/companies/" + company + "/documents?period=2027-04").get("total").asInt()).isEqualTo(1);
        assertThat(close(company, "2027-04").get("status").asString()).isEqualTo("CLOSED");
    }

    @Test
    void sefazDownResendsTheSameInvoiceLater() throws Exception {
        String company = ready("PRODUCTION");
        SEFAZ.down();
        JsonNode waiting = issue(company, 202);
        refused(422, "EMI-012", HttpMethod.POST, cancellation(waiting), because("Cliente desistiu da compra"));
        JsonNode next = issue(company);
        assertThat(next.get("number").asInt()).as("a que espera segura o número 1").isEqualTo(2);

        SEFAZ.down();
        runWork();
        assertThat(invoice(waiting).get("status").asString()).isEqualTo("PENDING");
        runWork();
        assertThat(invoice(waiting).get("status").asString()).isEqualTo("AUTHORIZED");
        assertThat(invoice(waiting).get("accessKey")).isEqualTo(waiting.get("accessKey"));
    }

    @Test
    void anUnreadableReplyIsNotAFailure() throws Exception {
        String company = ready("PRODUCTION");
        SEFAZ.garble();
        JsonNode invoice = issue(company, 202);
        assertThat(invoice.get("status").asString()).isEqualTo("PENDING");
        runWork();
        assertThat(invoice(invoice).get("status").asString()).isEqualTo("AUTHORIZED");
        assertThat(SEFAZ.authorizations).hasValue(1);
    }

    /** Nem com acesso direto ao banco a aplicação tira uma nota de "autorizada" sem cancelar. */
    @Test
    void theDatabaseKeepsAnAuthorizedInvoiceAuthorized() throws Exception {
        String id = issue(ready("PRODUCTION")).get("id").asString();
        try (var db = asApplication(); var statement = db.createStatement()) {
            statement.execute("select set_config('app.tenant_id', '" + tenant + "', false), set_config('app.system', 'on', false)");
            for (String status : new String[] {"PENDING", "REJECTED"}) {
                assertThatThrownBy(() -> statement.executeUpdate("update invoice set status = '" + status + "' where id = '" + id + "'"))
                    .hasMessageContaining("não muda mais");
            }
        }
    }

    @Test
    void rejectedNumberIsUsedAgainUnlessSefazSaysItIsTaken() throws Exception {
        String company = ready("PRODUCTION");
        SEFAZ.refuse("778", "Rejeição: Informado NCM inexistente");
        JsonNode error = refused(422, "EMI-004", HttpMethod.POST, invoices(company), order());
        assertThat(error.get("detail").asString()).contains("778", "NCM inexistente");
        assertThat(fetch("/api/invoices/" + error.get("details").get(0).get("invoiceId").asString()).get("status").asString())
            .isEqualTo("REJECTED");
        assertThat(fetch("/api/companies/" + company + "/documents?period=2027-04").get("total").asInt()).isZero();

        assertThat(issue(company).get("number").asInt()).as("sem buraco na sequência").isEqualTo(1);

        SEFAZ.refuse("539", "Rejeição: Duplicidade de NF-e, com diferença na Chave de Acesso");
        refused(422, "EMI-004", HttpMethod.POST, invoices(company), order());
        assertThat(issue(company).get("number").asInt()).as("o 2 já é de outra nota na SEFAZ").isEqualTo(3);
    }

    @Test
    void simultaneousInvoicesGetDifferentNumbers() throws Exception {
        String company = ready("PRODUCTION");
        var numbers = new ArrayList<Integer>();
        try (var executor = Executors.newFixedThreadPool(6)) {
            var tasks = IntStream.range(0, 6).mapToObj(_ -> (Callable<Integer>) () -> issue(company).get("number").asInt()).toList();
            for (var done : executor.invokeAll(tasks)) {
                numbers.add(done.get());
            }
        }
        assertThat(numbers).containsExactlyInAnyOrder(1, 2, 3, 4, 5, 6);
        assertThat(fetch("/api/companies/" + company + "/documents?period=2027-04").get("total").asInt()).isEqualTo(6);
    }

    @Test
    void lostCancellationReplyIsRecovered() throws Exception {
        String company = ready("PRODUCTION");
        JsonNode issued = issue(company);
        SEFAZ.loseReply();
        JsonNode waiting = read(send(HttpMethod.POST, cancellation(issued), because("Cliente desistiu da compra")).andExpect(status().is(202)));
        assertThat(waiting.get("status").asString()).isEqualTo("CANCELLING");
        String document = "/api/documents/" + issued.get("taxDocumentId").asString();
        assertThat(fetch(document).get("status").asString()).as("só sai da apuração depois de confirmado").isEqualTo("ACTIVE");

        runWork();
        assertThat(invoice(issued).get("status").asString()).isEqualTo("CANCELLED");
        assertThat(fetch(document).get("status").asString()).isEqualTo("CANCELLED");
        assertThat(SEFAZ.events).hasValue(1);
    }

    @Test
    void lateCancellationIsRefusedAndTheInvoiceStaysValid() throws Exception {
        String company = ready("PRODUCTION");
        JsonNode issued = issue(company);
        CLOCK.set(APRIL_15.plusHours(25));
        JsonNode error = refused(422, "EMI-013", HttpMethod.POST, cancellation(issued), because("Cliente desistiu da compra"));
        assertThat(error.get("detail").asString()).contains("501");
        assertThat(invoice(issued).get("status").asString()).isEqualTo("AUTHORIZED");
        assertThat(fetch("/api/documents/" + issued.get("taxDocumentId").asString()).get("status").asString()).isEqualTo("ACTIVE");
    }

    @Test
    void closedMonthBlocksCancellationBeforeAskingSefaz() throws Exception {
        String company = ready("PRODUCTION");
        JsonNode issued = issue(company);
        close(company, "2027-03");
        CLOCK.set(OffsetDateTime.parse("2027-05-03T09:00:00-03:00"));
        close(company, "2027-04");
        refused(422, "APU-004", HttpMethod.POST, cancellation(issued), because("Cliente desistiu da compra"));
        assertThat(SEFAZ.events).hasValue(0);
        assertThat(invoice(issued).get("status").asString()).isEqualTo("AUTHORIZED");
    }

    @Test
    void correctionLettersAreNumbered() throws Exception {
        String company = ready("TEST");
        JsonNode issued = issue(company);
        String url = "/api/invoices/" + issued.get("id").asString() + "/corrections";
        create(url, "{\"text\":\"Bairro correto: Batel, Curitiba\"}");
        JsonNode second = create(url, "{\"text\":\"Bairro correto: Batel. Número: 210\"}");
        assertThat(second.get("status").asString()).isEqualTo("AUTHORIZED");
        assertThat(second.get("events")).hasSize(2);
        assertThat(second.get("events").get(1).get("sequence").asInt()).isEqualTo(2);
        refused(400, "GER-001", HttpMethod.POST, url, "{\"text\":\"curto\"}");
    }

    @Test
    void numberingFollowsSeriesAndEnvironment() throws Exception {
        String company = ready("TEST");
        issue(company);
        issue(company);
        assertThat(settings(company, "PRODUCTION", "").get("nextNumber").asInt()).as("produção começa do 1").isEqualTo(1);
        assertThat(settings(company, "TEST", "").get("nextNumber").asInt()).as("de volta aos testes").isEqualTo(3);
        assertThat(settings(company, "TEST", ",\"series\":99").get("nextNumber").asInt()).isEqualTo(1);
        settings(company, "TEST", "");
        assertThat(read(settingsRequest(company, "TEST", ",\"nextNumber\":2").andExpect(status().is(422)))
            .get("code").asString()).isEqualTo("EMI-009");
    }

    @Test
    void numberAlreadyRegisteredByHandIsRefusedBeforeSefaz() throws Exception {
        String company = ready("PRODUCTION");
        register(company, sale("1", "100.00", "2027-04-10"));
        refused(422, "EMI-020", HttpMethod.POST, invoices(company), order());
        assertThat(SEFAZ.authorizations).hasValue(0);
        settings(company, "PRODUCTION", ",\"nextNumber\":2");
        assertThat(issue(company).get("number").asInt()).isEqualTo(2);
    }

    @Test
    void previewShowsTheWholeInvoiceWithoutUsingANumber() throws Exception {
        String company = ready("PRODUCTION");
        JsonNode preview = create(invoices(company) + "/preview", order("52998224725", ""));
        assertThat(preview.get("number").asInt()).isEqualTo(1);
        assertThat(preview.get("finalConsumer").asBoolean()).isTrue();
        JsonNode item = preview.get("items").get(0);
        assertThat(item.get("operationCode").asString()).isEqualTo("6108");
        // Paraná a 19,5%: 1200 x (19,5 - 12)% de diferença para o estado do cliente.
        amount(item.get("interstateShare"), "value", "90.00");
        amount(preview, "productsAmount", "1200.00");
        // Base 1200 - 144 - 90 = 966: CBS 100,46 e IBS 0,48 + 0,48.
        amount(preview, "totalAmount", "1301.42");
        assertThat(fetch(invoices(company) + "?period=2027-04").get("total").asInt()).isZero();
        assertThat(issue(company).get("number").asInt()).isEqualTo(1);
    }

    @Test
    void listIsPagedAndSearched() throws Exception {
        String company = ready("PRODUCTION");
        issue(company);
        SEFAZ.refuse("778", "Rejeição: Informado NCM inexistente");
        refused(422, "EMI-004", HttpMethod.POST, invoices(company), order());
        String list = invoices(company) + "?period=2027-04";
        assertThat(fetch(list).get("total").asInt()).isEqualTo(2);
        assertThat(fetch(list + "&size=1").get("items")).hasSize(1);
        assertThat(fetch(list + "&status=REJECTED").get("items").get(0).get("statusCode").asString()).isEqualTo("778");
        assertThat(fetch(list + "&search=curitiba").get("total").asInt()).isEqualTo(2);
        assertThat(fetch(list + "&search=ninguém").get("total").asInt()).isZero();
        assertThat(fetch(invoices(company) + "?period=2027-03").get("total").asInt()).isZero();
    }

    @Test
    void sefazStatusSaysWhenItIsSimulatedAndWhenItIsDown() throws Exception {
        String company = ready("TEST");
        String url = "/api/companies/" + company + "/sefaz-status";
        JsonNode up = fetch(url);
        assertThat(up.get("available").asBoolean()).isTrue();
        assertThat(up.get("simulated").asBoolean()).isTrue();
        SEFAZ.down();
        assertThat(fetch(url).get("available").asBoolean()).isFalse();
    }

    @Test
    void mistakesInTheOrderNameTheField() throws Exception {
        String company = company("11222333000181");
        refused(422, "EMI-002", HttpMethod.POST, invoices(company), order());
        profile("{\"taxSituation\":\"00\",\"inStateRate\":18}", "{\"taxSituation\":\"01\",\"rate\":0.65}");
        settings(company, "PRODUCTION", "");
        assertThat(refused(422, "EMI-006", HttpMethod.POST, invoices(company), order("11444777000162", "")).get("errors").get(0)
            .get("field").asString()).isEqualTo("recipient.taxId");
        assertThat(refused(422, "EMI-019", HttpMethod.POST, invoices(company), order().replace("600", "0.001")).get("errors").get(0)
            .get("field").asString()).isEqualTo("items[0].unitPrice");
        // CEP de um dígito a menos passa longe da SEFAZ.
        refused(400, "GER-001", HttpMethod.POST, invoices(company), order().replace("80010000", "8001000"));
        assertThat(SEFAZ.authorizations).hasValue(0);
    }

    // ------------------------------------------------------------------ importação de XML

    private JsonNode importXml(String company, java.util.Map<String, byte[]> files) throws Exception {
        var request = multipart("/api/companies/" + company + "/documents/import");
        files.forEach((name, content) -> request.file(new MockMultipartFile("files", name, "text/xml", content)));
        return read(mvc.perform(request.with(accountant(tenant))).andExpect(status().isOk()));
    }

    private JsonNode importOne(String company, String xml) throws Exception {
        return importXml(company, java.util.Map.of("invoice.xml", xml.getBytes(StandardCharsets.UTF_8))).get("files").get(0);
    }

    /** A nota que uma empresa emitiu é a compra da outra: os valores têm de ser os mesmos dos dois lados. */
    @Test
    void importedPurchaseKeepsSupplierTaxesAndOriginalFile() throws Exception {
        String seller = ready("PRODUCTION");
        JsonNode sold = issue(seller);
        String xml = xml("/api/invoices/" + sold.get("id").asString() + "/xml");
        String buyer = company("11444777000161");

        JsonNode line = importOne(buyer, xml);
        assertThat(line.get("outcome").asString()).as(line.toString()).isEqualTo("REGISTERED");
        JsonNode purchase = fetch("/api/documents/" + line.get("document").get("id").asString());
        assertThat(purchase.get("type").asString()).isEqualTo("PURCHASE");
        assertThat(purchase.get("source").asString()).isEqualTo("IMPORTED");
        assertThat(purchase.get("counterparty").get("taxId").asString()).isEqualTo("11222333000181");
        assertThat(purchase.get("credit").get("status").asString()).isEqualTo("PENDING");
        amount(purchase, "cbs", "109.82");
        amount(purchase, "icms", "144.00");
        amount(purchase, "totalAmount", "1310.88");
        assertThat(xml("/api/documents/" + purchase.get("id").asString() + "/xml")).isEqualTo(xml);

        assertThat(importOne(buyer, xml).get("outcome").asString()).isEqualTo("DUPLICATE");
        assertThat(importOne(seller, xml).get("outcome").asString()).as("emitida aqui, já está registrada").isEqualTo("DUPLICATE");
        assertThat(importOne(company("11222333000262"), xml).get("code").asString()).as("nota de outra empresa").isEqualTo("FIS-026");

        JsonNode cancelled = create(cancellation(sold), because("Cliente desistiu da compra"));
        String event = xml("/api/invoices/" + sold.get("id").asString() + "/events/" + cancelled.get("events").get(0).get("id").asString() + "/xml");
        assertThat(importOne(buyer, event).get("outcome").asString()).isEqualTo("CANCELLED");
        assertThat(fetch("/api/documents/" + purchase.get("id").asString()).get("status").asString()).isEqualTo("CANCELLED");
    }

    /** Um arquivo ruim no pacote não impede os bons, e nenhum XML sem valor fiscal entra. */
    @Test
    void badFilesAreRefusedOneByOne() throws Exception {
        String seller = ready("PRODUCTION");
        String good = xml("/api/invoices/" + issue(seller).get("id").asString() + "/xml");
        settings(seller, "TEST", "");
        String test = xml("/api/invoices/" + issue(seller).get("id").asString() + "/xml");
        String buyer = company("11444777000161");

        var zipped = new java.io.ByteArrayOutputStream();
        try (var zip = new java.util.zip.ZipOutputStream(zipped)) {
            for (var file : java.util.Map.of("notas/a.xml", good.replace("<vCBS>109.82</vCBS>", "<vCBS>999.99</vCBS>"), "notas/b.xml", test,
                    "notas/c.xml", good.replaceFirst("(?s)<protNFe.*</protNFe>", ""), "notas/d.xml", "isto não é XML",
                    "notas/danfe.pdf", "%PDF-", "notas/e.xml", good).entrySet()) {
                zip.putNextEntry(new java.util.zip.ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
            }
        }
        JsonNode report = importXml(buyer, java.util.Map.of("abril.zip", zipped.toByteArray()));
        var codes = new java.util.TreeMap<String, String>();
        report.get("files").forEach(f -> codes.put(f.get("file").asString(), f.get("outcome").asString().equals("REGISTERED") ? "ok" : f.get("code").asString()));
        assertThat(codes).containsEntry("a.xml", "FIS-024").containsEntry("b.xml", "FIS-022").containsEntry("c.xml", "FIS-023")
            .containsEntry("d.xml", "FIS-021").containsEntry("e.xml", "ok").hasSize(5);
        assertThat(report.get("refused").asInt()).isEqualTo(4);
        assertThat(report.get("registered").asInt()).isEqualTo(1);
        assertThat(fetch("/api/companies/" + buyer + "/documents?period=2027-04").get("total").asInt()).isEqualTo(1);
    }

    // ------------------------------------------------------------------ certificado

    @Test
    void onlyTheCredentialsRoleUploadsTheCertificate() throws Exception {
        String company = ready("PRODUCTION");
        role("Certificados", "\"CREDENTIALS\":\"WRITE\"");
        var keeper = member("Gil Guarda", "Certificados");
        var attendant = member("Lia Atendente", "Atendente");
        byte[] file = TestCertificates.company("11222333000181");

        for (var attempt : List.of(Map.entry(attendant, 403), Map.entry(keeper, 200))) {
            mvc.perform(multipart(HttpMethod.PUT, "/api/companies/" + company + "/certificate")
                .file(new MockMultipartFile("file", "company.pfx", "application/x-pkcs12", file))
                .part(new MockPart("password", TestCertificates.PASSWORD.getBytes(StandardCharsets.UTF_8)))
                .with(attempt.getKey())).andExpect(status().is(attempt.getValue()));
        }
        send(keeper, HttpMethod.DELETE, "/api/companies/" + company + "/certificate", null).andExpect(status().is2xxSuccessful());
    }

    private ResultActions upload(String company, byte[] file, String password) throws Exception {
        return mvc.perform(multipart(HttpMethod.PUT, "/api/companies/" + company + "/certificate")
            .file(new MockMultipartFile("file", "company.pfx", "application/x-pkcs12", file))
            .part(new MockPart("password", password.getBytes(StandardCharsets.UTF_8)))
            .with(accountant(tenant)));
    }

    @Test
    void certificateIsCheckedStoredSealedAndSignsForTheWholeTaxIdRoot() throws Exception {
        String company = ready("PRODUCTION");
        String url = "/api/companies/" + company + "/certificate";
        refused(404, "EMI-022", HttpMethod.GET, url, null);

        byte[] file = TestCertificates.company("11222333000181");
        assertThat(read(upload(company, file, "senha errada").andExpect(status().is(422))).get("code").asString()).isEqualTo("EMI-015");
        assertThat(read(upload(company, TestCertificates.company("11444777000161"), TestCertificates.PASSWORD).andExpect(status().is(422)))
            .get("code").asString()).isEqualTo("EMI-016");
        assertThat(read(upload(company, TestCertificates.expired("11222333000181"), TestCertificates.PASSWORD).andExpect(status().is(422)))
            .get("code").asString()).isEqualTo("EMI-017");

        String saved = upload(company, file, TestCertificates.PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(saved).contains("\"taxId\":\"11222333000181\"", "\"expired\":false").doesNotContain(TestCertificates.PASSWORD);

        try (var db = asOwner(); var rows = db.prepareStatement(
                "select certificate, certificate_password from company_certificate where tenant_id = ?")) {
            rows.setObject(1, tenant);
            var row = rows.executeQuery();
            assertThat(row.next()).isTrue();
            assertThat(row.getBytes(1)).isNotEqualTo(file).hasSizeGreaterThan(file.length);
            assertThat(new String(row.getBytes(2), StandardCharsets.ISO_8859_1)).doesNotContain(TestCertificates.PASSWORD);
        }
        assertThat(fetch("/api/companies/" + company + "/audit").toString())
            .as("a trilha diz que o certificado entrou, sem guardar o conteúdo")
            .contains("company_certificate").doesNotContain("certificate_password", TestCertificates.PASSWORD);

        // A filial usa o mesmo certificado, e a nota sai assinada com ele.
        String branch = company("11222333000262");
        settings(branch, "PRODUCTION", "");
        String signed = xml("/api/invoices/" + issue(branch).get("id").asString() + "/xml");
        String base64 = java.util.Base64.getEncoder().encodeToString(
            DigitalCertificate.load(file, TestCertificates.PASSWORD.toCharArray()).certificate().getEncoded());
        assertThat(signed).contains("<X509Certificate>" + base64 + "</X509Certificate>");

        send(accountant(UUID.randomUUID()), HttpMethod.GET, url, null).andExpect(status().isNotFound());
        send(HttpMethod.DELETE, url, null).andExpect(status().isNoContent());
        refused(404, "EMI-022", HttpMethod.GET, url, null);
    }

    @Test
    void expiredCertificateStopsTheInvoiceBeforeTheNumber() throws Exception {
        String company = ready("PRODUCTION");
        upload(company, TestCertificates.company("11222333000181"), TestCertificates.PASSWORD).andExpect(status().isOk());
        CLOCK.set(OffsetDateTime.parse("2037-04-15T12:00:00-03:00"));
        refused(422, "EMI-017", HttpMethod.POST, invoices(company), order());
        assertThat(fetch(invoices(company) + "?period=2037-04").get("total").asInt()).isZero();
    }

    // ------------------------------------------------------------------ Simples Nacional

    @Test
    void simplifiedCompanyPaysOneGuideForTheMonth() throws Exception {
        String company = company("11222333000181", "SIMPLIFIED");
        profile("{\"taxSituation\":\"102\"}", "{\"taxSituation\":\"49\"}");
        settings(company, "PRODUCTION", "");
        CLOCK.set(OffsetDateTime.parse("2027-03-20T10:00:00-03:00"));

        assertThat(refused(422, "FIS-019", HttpMethod.POST, invoices(company), order()).get("errors").get(0).get("field").asString())
            .isEqualTo("items[0].activityCode");
        String rates = "/api/companies/" + company + "/simplified-rates";
        refused(400, "GER-001", HttpMethod.PUT, rates + "/2027-03",
            "{\"rates\":[{\"activityCode\":\"01\",\"totalRate\":4,\"cbsRate\":4,\"ibsRate\":1}]}");
        read(send(HttpMethod.PUT, rates + "/2027-03",
            "{\"rates\":[{\"activityCode\":\"01\",\"totalRate\":7.3,\"cbsRate\":0.77,\"ibsRate\":0.05}]}").andExpect(status().isOk()));
        assertThat(fetch(rates + "?year=2027").get(0).get("rates").get(0).get("totalRate").decimalValue()).isEqualByComparingTo("7.3");

        JsonNode issued = issue(company);
        amount(issued, "totalAmount", "1200.00");
        amount(issued, "cbs", "9.24");
        assertThat(SCHEMA.validateAuthorized(xml("/api/invoices/" + issued.get("id").asString() + "/xml"))).isEmpty();
        register(company, sale("900", "800.00", "2027-03-19"));

        CLOCK.set(APRIL_15);
        JsonNode month = fetch(period(company, "2027-03"));
        amount(month, "simplifiedTax", "146.00"); // 2000 x 7,3%
        amount(month, "cbsPayable", "0.00");
        amount(close(company, "2027-03"), "simplifiedTax", "146.00");
        awaitEntries(company, "2027-03", 3);
        assertThat(balance(company, "2027-03", "2.1.3.09")).isEqualByComparingTo("146.00");
        assertThat(balance(company, "2027-03", "2.1.3.01")).as("CBS vai dentro da guia").isEqualByComparingTo("0");
        refused(422, "APU-004", HttpMethod.PUT, rates + "/2027-03",
            "{\"rates\":[{\"activityCode\":\"01\",\"totalRate\":8,\"cbsRate\":1,\"ibsRate\":0}]}");

        create(period(company, "2027-03") + "/reopen", "{\"reason\":\"Alíquota do mês estava errada\"}");
        awaitEntries(company, "2027-03", 4);
        assertThat(balance(company, "2027-03", "2.1.3.09")).as("a guia lançada foi estornada").isEqualByComparingTo("0");
    }

    @Test
    void simplifiedMonthDoesNotCloseWithoutTheRate() throws Exception {
        String company = company("11222333000181", "SIMPLIFIED");
        String rates = "/api/companies/" + company + "/simplified-rates/2027-03";
        send(HttpMethod.PUT, rates, "{\"rates\":[{\"activityCode\":\"01\",\"totalRate\":4,\"cbsRate\":0.5,\"ibsRate\":0}]}")
            .andExpect(status().isOk());
        register(company, sale("1", "1000.00", "2027-03-10"));
        send(HttpMethod.PUT, rates, "{\"rates\":[{\"activityCode\":\"07\",\"totalRate\":6,\"cbsRate\":0.5,\"ibsRate\":0}]}")
            .andExpect(status().isOk());
        assertThat(refused(422, "APU-009", HttpMethod.POST, period(company, "2027-03") + "/close", null).get("detail").asString())
            .contains("01");
        assertThat(fetch(period(company, "2027-03")).get("missingRates").get(0).asString()).isEqualTo("01");
        String regular = company("11444777000161");
        refused(422, "FIS-020", HttpMethod.PUT, "/api/companies/" + regular + "/simplified-rates/2027-03",
            "{\"rates\":[{\"activityCode\":\"01\",\"totalRate\":4,\"cbsRate\":0.5,\"ibsRate\":0}]}");
    }
}
