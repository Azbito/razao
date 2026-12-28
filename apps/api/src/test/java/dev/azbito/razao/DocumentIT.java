package dev.azbito.razao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

/** Registro de documentos: conferências, repetição, crédito, cancelamento e busca. */
class DocumentIT extends IntegrationTest {

    private static final String TAX_ID = "11222333000181";

    @Test
    void sameInvoiceIsNotRegisteredTwice() throws Exception {
        String company = company(TAX_ID);
        String url = "/api/companies/" + company + "/documents";
        register(company, purchase("0007", "500.00", "2027-03-10"));

        JsonNode error = refused(422, "FIS-012", HttpMethod.POST, url, purchase("7", "500.00", "2027-03-10"));
        assertThat(error.get("errors").get(0).get("field").asString()).isEqualTo("number");

        // Mesmo número de outro fornecedor é outra nota.
        register(company, purchase("7", "500.00", "2027-03-10").replace("12.345.678/0001-95", "11.444.777/0001-61"));
    }

    @Test
    void repeatedRequestWithTheSameKeyReturnsTheSameDocument() throws Exception {
        String company = company(TAX_ID);
        String url = "/api/companies/" + company + "/documents";
        String key = UUID.randomUUID().toString();
        var responses = IntStream.range(0, 2).mapToObj(_ -> {
            try {
                return mvc.perform(post(url).with(accountant(tenant)).header("Idempotency-Key", key)
                    .contentType(MediaType.APPLICATION_JSON).content(sale("1", "100.00", "2027-03-10"))).andReturn().getResponse();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }).toList();

        assertThat(responses).allSatisfy(r -> assertThat(r.getStatus()).isEqualTo(201));
        assertThat(responses.get(1).getContentAsString()).isEqualTo(responses.get(0).getContentAsString());
        assertThat(responses.get(1).getHeader("Idempotent-Replayed")).isEqualTo("true");
        assertThat(fetch(url + "?period=2027-03").get("total").asInt()).isEqualTo(1);

        // A mesma chave com outro conteúdo é engano de quem chama.
        var other = mvc.perform(post(url).with(accountant(tenant)).header("Idempotency-Key", key)
            .contentType(MediaType.APPLICATION_JSON).content(sale("2", "100.00", "2027-03-10")));
        assertThat(read(other).get("code").asString()).isEqualTo("GER-010");
        // Chave de outro escritório não interfere.
        var neighbour = mvc.perform(post(url).with(accountant(UUID.randomUUID())).header("Idempotency-Key", key)
            .contentType(MediaType.APPLICATION_JSON).content(sale("1", "100.00", "2027-03-10")));
        assertThat(neighbour.andReturn().getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    void simultaneousRequestsWithTheSameKeyCreateOneDocument() throws Exception {
        String company = company(TAX_ID);
        String url = "/api/companies/" + company + "/documents";
        String key = UUID.randomUUID().toString();
        // Números diferentes de propósito: quem segura o segundo envio é a chave, não a nota repetida.
        var statuses = IntStream.range(0, 6).mapToObj(_ -> CompletableFuture.supplyAsync(() -> {
            try {
                return mvc.perform(post(url).with(accountant(tenant)).header("Idempotency-Key", key)
                    .contentType(MediaType.APPLICATION_JSON).content(sale("1", "100.00", "2027-03-10"))).andReturn()
                    .getResponse().getStatus();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        })).map(CompletableFuture::join).toList();

        assertThat(statuses).contains(201).allMatch(s -> s == 201 || s == 409);
        assertThat(fetch(url + "?period=2027-03").get("total").asInt()).isEqualTo(1);
    }

    @Test
    void wrongDataIsRefusedAndPointsToTheField() throws Exception {
        String company = company(TAX_ID);
        String url = "/api/companies/" + company + "/documents";

        JsonNode future = refused(422, "FIS-009", HttpMethod.POST, url, sale("1", "100.00", "2027-04-20"));
        assertThat(future.get("errors").get(0).get("field").asString()).isEqualTo("issuedAt");
        JsonNode noSupplier = refused(422, "FIS-011", HttpMethod.POST, url, document("PURCHASE", "1", "100.00", "2027-03-10", ""));
        assertThat(noSupplier.get("errors").get(0).get("field").asString()).isEqualTo("counterparty.taxId");
        refused(422, "FIS-018", HttpMethod.POST, url,
            purchase("1", "100.00", "2027-03-10").replace("12.345.678/0001-95", "12.345.678/0001-00"));
        // Chave com um dígito trocado, e chave certa de outra nota.
        refused(422, "FIS-007", HttpMethod.POST, url, purchase("1", "100.00", "2027-03-10")
            .replace("\"series\"", "\"accessKey\":\"35270312345678000195550010000000011000000012\",\"series\""));
        JsonNode unreadable = refused(400, "GER-003", HttpMethod.POST, url, sale("1", "\"dez\"", "2027-03-10"));
        assertThat(unreadable.get("errors").get(0).get("field").asString()).isEqualTo("items[0].amount");
    }

    @Test
    void companyChecksStateAndCity() throws Exception {
        String body = """
            {"taxId":"11222333000181","legalName":"Mercadinho","state":"%s","cityCode":%s,"regime":"REGULAR"}
            """;
        JsonNode city = refused(422, "EMP-009", HttpMethod.POST, "/api/companies", body.formatted("RJ", "3554003"));
        assertThat(city.get("errors").get(0).get("field").asString()).isEqualTo("cityCode");
        refused(422, "EMP-010", HttpMethod.POST, "/api/companies", body.formatted("XX", "3554003"));

        String company = company(TAX_ID);
        JsonNode updated = read(send(HttpMethod.PUT, "/api/companies/" + company, """
            {"legalName":"Mercadinho Novo","state":"PR","cityCode":4106902,"regime":"REGULAR","recoversPisCofins":true}
            """));
        assertThat(updated.get("legalName").asString()).isEqualTo("Mercadinho Novo");
        assertThat(updated.get("state").asString()).isEqualTo("PR");
        assertThat(updated.get("recoversPisCofins").asBoolean()).isTrue();
        assertThat(updated.get("taxId").asString()).isEqualTo(TAX_ID);

        // Filial não fica em regime diferente do da matriz: cadastro recusado, e a troca vale para as duas.
        refused(422, "EMP-011", HttpMethod.POST, "/api/companies", """
            {"taxId":"11222333000262","legalName":"Filial","state":"PR","cityCode":4106902,"regime":"SIMPLIFIED"}
            """);
        String branch = company("11222333000262");
        send(HttpMethod.PUT, "/api/companies/" + branch, """
            {"legalName":"Filial","state":"PR","cityCode":4106902,"regime":"SIMPLIFIED"}
            """);
        assertThat(fetch("/api/companies/" + company).get("regime").asString()).isEqualTo("SIMPLIFIED");
    }

    /** O crédito só entra na apuração depois de confirmado, e no mês escolhido. */
    @Test
    void purchaseCreditWaitsForConfirmation() throws Exception {
        String company = company(TAX_ID);
        String purchase = register(company, purchase("1", "1000.00", "2027-03-10")).get("id").asString();
        awaitEntries(company, "2027-03", 1);
        assertThat(balance(company, "2027-03", "1.1.4.03")).as("CBS a apropriar").isEqualByComparingTo("104.00");

        JsonNode march = fetch(period(company, "2027-03"));
        amount(march, "creditCbs", "0");
        amount(march, "pendingCreditCbs", "104.00");
        assertThat(fetch("/api/companies/" + company + "/pending-credits").get("total").asInt()).isEqualTo(1);

        JsonNode confirmed = confirmCredit(company, "2027-04", purchase).get(0);
        assertThat(confirmed.get("credit").get("period").asString()).isEqualTo("2027-04");
        amount(fetch(period(company, "2027-03")), "creditCbs", "0");
        amount(fetch(period(company, "2027-04")), "creditCbs", "104.00");
        refused(422, "FIS-015", HttpMethod.POST, "/api/companies/" + company + "/credit-confirmations",
            "{\"period\":\"2027-04\",\"documentIds\":[\"" + purchase + "\"]}");
        awaitEntries(company, "2027-04", 1);
        assertThat(balance(company, "2027-04", "1.1.4.01")).as("CBS a recuperar").isEqualByComparingTo("104.00");
        assertThat(balance(company, "2027-04", "1.1.4.03")).as("nada mais a apropriar").isEqualByComparingTo("0");

        send(HttpMethod.DELETE, "/api/documents/" + purchase + "/credit-confirmation", null);
        amount(fetch(period(company, "2027-04")), "creditCbs", "0");
        awaitEntries(company, "2027-04", 2);
        assertThat(balance(company, "2027-04", "1.1.4.03")).isEqualByComparingTo("104.00");
    }

    @Test
    void cancellingReversesTheEntriesAndFreesTheNumber() throws Exception {
        String company = company(TAX_ID);
        String sale = register(company, sale("1", "1000.00", "2027-03-10")).get("id").asString();
        String purchase = register(company, purchase("1", "500.00", "2027-03-10")).get("id").asString();
        confirmCredit(company, "2027-03", purchase);

        JsonNode cancelled = create("/api/documents/" + sale + "/cancellation", "{\"reason\":\"digitada errada\"}");
        assertThat(cancelled.get("status").asString()).isEqualTo("CANCELLED");
        create("/api/documents/" + purchase + "/cancellation", "{\"reason\":\"digitada errada\"}");
        refused(422, "FIS-013", HttpMethod.POST, "/api/documents/" + sale + "/cancellation", "{\"reason\":\"de novo aqui\"}");

        JsonNode march = fetch(period(company, "2027-03"));
        assertThat(march.get("documentCount").asInt()).isZero();
        amount(march, "debitCbs", "0");
        amount(march, "creditCbs", "0");
        // Venda, compra, crédito e um estorno de cada: tudo zera.
        awaitEntries(company, "2027-03", 6);
        for (String account : List.of("1.1.2.01", "3.1.1.01", "2.1.3.01", "2.1.1.01", "1.1.4.01", "1.1.4.03", "1.1.3.01")) {
            assertThat(balance(company, "2027-03", account)).as(account).isEqualByComparingTo("0");
        }
        register(company, sale("1", "900.00", "2027-03-10"));
    }

    @Test
    void documentOfAClosedMonthIsNotCancelled() throws Exception {
        String company = company(TAX_ID);
        String sale = register(company, sale("1", "1000.00", "2027-03-10")).get("id").asString();
        close(company, "2027-03");
        refused(422, "APU-004", HttpMethod.POST, "/api/documents/" + sale + "/cancellation", "{\"reason\":\"digitada errada\"}");
    }

    /** ICMS, PIS e COFINS da nota chegam ao razão e saem da base da CBS e do IBS. */
    @Test
    void ledgerMatchesTheInvoice() throws Exception {
        String company = company(TAX_ID);
        JsonNode sale = register(company, sale("1", "1000.00", "2027-03-10")
            .replace("\"amount\":1000.00", "\"amount\":1000.00,\"icms\":180.00,\"pis\":6.50,\"cofins\":30.00")
            .replaceFirst("\"model\"", "\"ipi\":50.00,\"icmsSt\":20.00,\"model\""));
        amount(sale, "cbs", "81.48"); // 10,4% de 783,50
        amount(sale, "totalAmount", "1152.26");

        awaitEntries(company, "2027-03", 1);
        assertThat(balance(company, "2027-03", "1.1.2.01")).as("clientes").isEqualByComparingTo("1152.26");
        assertThat(balance(company, "2027-03", "3.1.1.01")).as("revenue").isEqualByComparingTo("1000.00");
        assertThat(balance(company, "2027-03", "2.1.3.04")).as("ICMS a recolher").isEqualByComparingTo("180.00");
        assertThat(balance(company, "2027-03", "2.1.3.05")).as("PIS a recolher").isEqualByComparingTo("6.50");
        assertThat(balance(company, "2027-03", "2.1.3.06")).as("COFINS a recolher").isEqualByComparingTo("30.00");
        assertThat(balance(company, "2027-03", "2.1.3.07")).as("IPI a recolher").isEqualByComparingTo("50.00");
        assertThat(balance(company, "2027-03", "2.1.3.08")).as("ICMS-ST a recolher").isEqualByComparingTo("20.00");
    }

    @Test
    void listIsPagedAndSearchable() throws Exception {
        String company = company(TAX_ID);
        for (int i = 1; i <= 5; i++) {
            register(company, sale(String.valueOf(i), "10.00", "2027-03-1" + i));
        }
        register(company, purchase("900", "10.00", "2027-03-10"));
        String url = "/api/companies/" + company + "/documents?period=2027-03";

        JsonNode page = fetch(url + "&page=1&size=4");
        assertThat(page.get("total").asInt()).isEqualTo(6);
        assertThat(page.get("items").size()).isEqualTo(2);
        assertThat(fetch(url + "&type=PURCHASE").get("total").asInt()).isEqualTo(1);
        assertThat(fetch(url + "&search=cerealista").get("total").asInt()).isEqualTo(1);
        assertThat(fetch(url + "&search=%25").get("total").asInt()).as("% é texto, não coringa").isZero();
        refused(400, "GER-001", HttpMethod.GET, url + "&size=9999", null);

        awaitEntries(company, "2027-03", 6);
        JsonNode entries = fetch("/api/companies/" + company + "/journal-entries?from=2027-03-01&to=2027-03-31&size=2&search=venda");
        assertThat(entries.get("total").asInt()).isEqualTo(5);
        assertThat(entries.get("items").size()).isEqualTo(2);
        assertThat(entries.get("items").get(0).get("lines").size()).isGreaterThan(1);
    }
}
