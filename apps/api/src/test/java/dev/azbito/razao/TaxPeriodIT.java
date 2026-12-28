package dev.azbito.razao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

/** Apuração: transporte de crédito, fechamento em ordem, reabertura, matriz e filial, período de teste. */
class TaxPeriodIT extends IntegrationTest {

    private static final String HEAD = "11222333000181";
    private static final String BRANCH = "11222333000262";

    /** Os créditos somem se o mês sem movimento quebrar a corrente. */
    @Test
    void creditCrossesMonthsWithoutMovement() throws Exception {
        CLOCK.set(OffsetDateTime.parse("2027-07-10T12:00:00-03:00"));
        String company = company(HEAD);
        String purchase = register(company, purchase("1", "1000.00", "2027-03-10")).get("id").asString();
        confirmCredit(company, "2027-03", purchase);
        register(company, sale("2", "400.00", "2027-06-10"));

        // Ainda sem fechar nada: a prévia de junho já traz o crédito de março.
        amount(fetch(period(company, "2027-06")), "carriedCbs", "104.00");

        for (String month : new String[] {"2027-03", "2027-04", "2027-05"}) {
            amount(close(company, month), "cbsCreditBalance", "104.00");
        }
        JsonNode june = close(company, "2027-06");
        amount(june, "carriedCbs", "104.00");
        amount(june, "debitCbs", "41.60");
        amount(june, "cbsPayable", "0");
        amount(june, "cbsCreditBalance", "62.40");
        amount(fetch(period(company, "2027-07")), "carriedCbs", "62.40");
    }

    @Test
    void monthClosesOnlyAfterItEndsAndInOrder() throws Exception {
        String company = company(HEAD);
        register(company, sale("1", "100.00", "2027-03-10"));
        register(company, sale("2", "100.00", "2027-04-10"));

        assertThat(fetch(period(company, "2027-04")).get("canClose").asBoolean()).isFalse();
        JsonNode early = refused(422, "APU-005", HttpMethod.POST, period(company, "2027-04") + "/close", null);
        assertThat(early.get("detail").asString()).contains("01/05/2027");

        CLOCK.set(OffsetDateTime.parse("2027-05-02T12:00:00-03:00"));
        assertThat(fetch(period(company, "2027-04")).get("previousOpen").asString()).isEqualTo("2027-03");
        refused(422, "APU-003", HttpMethod.POST, period(company, "2027-04") + "/close", null);

        close(company, "2027-03");
        close(company, "2027-04");
        refused(422, "APU-002", HttpMethod.POST, period(company, "2027-04") + "/close", null);
    }

    @Test
    void closedMonthRefusesSalesAndSendsLatePurchasesToTheFirstOpenMonth() throws Exception {
        String company = company(HEAD);
        register(company, sale("1", "100.00", "2027-03-10"));
        close(company, "2027-03");

        refused(422, "APU-004", HttpMethod.POST, "/api/companies/" + company + "/documents", sale("2", "50.00", "2027-03-20"));
        refused(422, "APU-004", HttpMethod.POST, "/api/companies/" + company + "/documents", sale("3", "50.00", "2027-02-20"));

        JsonNode late = register(company, purchase("77", "500.00", "2027-03-28"));
        assertThat(late.get("period").asString()).isEqualTo("2027-04");
        assertThat(late.get("postedOn").asString()).isEqualTo("2027-04-01");
        assertThat(fetch(period(company, "2027-03")).get("documentCount").asInt()).isEqualTo(1);
    }

    @Test
    void reopeningRestoresTheMonthAndReversesTheEntry() throws Exception {
        String company = company(HEAD);
        register(company, sale("1", "1000.00", "2027-03-10"));
        String purchase = register(company, purchase("2", "500.00", "2027-03-11")).get("id").asString();
        confirmCredit(company, "2027-03", purchase);
        close(company, "2027-03");
        awaitEntries(company, "2027-03", 4);
        assertThat(balance(company, "2027-03", "2.1.3.01")).isEqualByComparingTo("52.00");

        JsonNode open = create(period(company, "2027-03") + "/reopen", "{\"reason\":\"nota esquecida\"}");
        assertThat(open.get("status").asString()).isEqualTo("OPEN");
        assertThat(open.get("history").get(0).get("reopenReason").asString()).isEqualTo("nota esquecida");
        assertThat(open.get("history").get(0).get("reopenedBy").asString()).isEqualTo("Ana Contadora");
        awaitEntries(company, "2027-03", 5);
        assertThat(balance(company, "2027-03", "2.1.3.01")).as("CBS volta ao valor cheio").isEqualByComparingTo("104.00");

        register(company, sale("3", "100.00", "2027-03-20"));
        amount(close(company, "2027-03"), "cbsPayable", "62.40");
        awaitEntries(company, "2027-03", 7);
        assertThat(balance(company, "2027-03", "2.1.3.01")).isEqualByComparingTo("62.40");
        assertThat(fetch(period(company, "2027-03")).get("history").size()).isEqualTo(2);
    }

    @Test
    void onlyTheLastClosedMonthReopens() throws Exception {
        CLOCK.set(OffsetDateTime.parse("2027-05-02T12:00:00-03:00"));
        String company = company(HEAD);
        close(company, "2027-03");
        close(company, "2027-04");

        JsonNode refused = refused(422, "APU-006", HttpMethod.POST, period(company, "2027-03") + "/reopen", "{\"reason\":\"errei o mês\"}");
        assertThat(refused.get("detail").asString()).contains("2027-04");
        refused(422, "APU-007", HttpMethod.POST, period(company, "2027-05") + "/reopen", "{\"reason\":\"errei o mês\"}");
    }

    /** LC 214/2025, art. 42: a apuração soma todos os estabelecimentos do contribuinte. */
    @Test
    void headOfficeAndBranchesShareOneTaxPeriod() throws Exception {
        String branch = company(BRANCH);
        String head = company(HEAD);
        register(head, sale("1", "1000.00", "2027-03-10"));
        String purchase = register(branch, purchase("2", "600.00", "2027-03-11")).get("id").asString();
        confirmCredit(branch, "2027-03", purchase);

        for (String company : new String[] {head, branch}) {
            JsonNode shared = fetch(period(company, "2027-03"));
            amount(shared, "cbsPayable", "41.60");
            assertThat(shared.get("companies").size()).isEqualTo(2);
            assertThat(shared.get("companies").get(0).get("taxId").asString()).as("matriz primeiro").isEqualTo(HEAD);
        }
        close(branch, "2027-03");
        assertThat(fetch(period(head, "2027-03")).get("status").asString()).isEqualTo("CLOSED");
        refused(422, "APU-004", HttpMethod.POST, "/api/companies/" + head + "/documents", sale("9", "50.00", "2027-03-20"));

        // A filial passa o crédito para a matriz pela conta corrente, e as duas pontas se anulam.
        awaitEntries(head, "2027-03", 2);
        awaitEntries(branch, "2027-03", 3);
        assertThat(balance(head, "2027-03", "2.1.3.01")).as("CBS a recolher na matriz").isEqualByComparingTo("41.60");
        assertThat(balance(branch, "2027-03", "1.1.4.01")).as("CBS a recuperar na filial").isEqualByComparingTo("0");
        assertThat(balance(head, "2027-03", "1.1.5.01").add(balance(branch, "2027-03", "1.1.5.01"))).isEqualByComparingTo("0");
    }

    /** Até 28/02/2027 CBS e IBS aparecem na nota, mas nada é devido nem vira crédito. */
    @Test
    void testPeriodOwesNothing() throws Exception {
        String company = company(HEAD);
        JsonNode sale = register(company, sale("1", "1000.00", "2027-02-10"));
        amount(sale, "cbs", "104.00");
        amount(sale, "totalAmount", "1000.00");
        JsonNode purchase = register(company, purchase("2", "3000.00", "2027-02-11"));
        assertThat(purchase.get("credit").get("status").asString()).isEqualTo("NONE");

        JsonNode february = close(company, "2027-02");
        assertThat(february.get("collected").asBoolean()).isFalse();
        amount(february, "debitCbs", "104.00");
        amount(february, "cbsPayable", "0");
        amount(february, "cbsCreditBalance", "0");
        amount(fetch(period(company, "2027-03")), "carriedCbs", "0");

        awaitEntries(company, "2027-02", 2);
        assertThat(balance(company, "2027-02", "2.1.3.01")).as("sem CBS no passivo").isEqualByComparingTo("0");
        assertThat(balance(company, "2027-02", "3.1.1.01")).as("receita cheia").isEqualByComparingTo("1000.00");
    }

    /** Fechar e registrar ao mesmo tempo: ou a nota entra na soma, ou é recusada. Nunca fica de fora calada. */
    @Test
    void closingNeverLeavesADocumentBehind() throws Exception {
        String company = company(HEAD);
        register(company, sale("1000", "100.00", "2027-03-05"));

        var registrations = IntStream.range(0, 12).mapToObj(i -> CompletableFuture.supplyAsync(() -> {
            try {
                return send(HttpMethod.POST, "/api/companies/" + company + "/documents",
                    sale(String.valueOf(i + 1), "100.00", "2027-03-10")).andReturn().getResponse().getStatus();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        })).toList();
        send(HttpMethod.POST, period(company, "2027-03") + "/close", null).andExpect(status().isOk());
        long accepted = registrations.stream().map(CompletableFuture::join).filter(s -> s == 201).count();

        assertThat(fetch(period(company, "2027-03")).get("documentCount").asLong()).isEqualTo(accepted + 1);
        assertThat(fetch("/api/companies/" + company + "/documents?period=2027-03").get("total").asLong()).isEqualTo(accepted + 1);
    }
}
