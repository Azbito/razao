package dev.azbito.razao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.fiscal.AccessKey;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/** Receita Federal: credencial, extrato que confirma crédito, conferência nota a nota e DARF. */
class TaxAuthorityIT extends IntegrationTest {

    private static final String TAX_ID = "11222333000181";
    private static final String SUPPLIER = "12345678000195";
    private static final String REQUEST = "AUTHORITY_REQUEST";

    private String company;
    /** O último pedido feito pelo teste: com o relógio parado, a hora não desempata. */
    private String asked;

    private String url(String path) {
        return "/api/companies/" + company + path;
    }

    private void connected() throws Exception {
        company = company(TAX_ID);
        saveCredential(FakeAuthority.CLIENT_SECRET);
        // Os extratos automáticos têm teste próprio; aqui cada teste pede o seu.
        cancelWork("AUTHORITY_DAILY_CHECK");
        cancelWork(REQUEST);
        try (var db = asOwner(); var statement = db.createStatement()) {
            statement.executeUpdate("delete from authority_request where tenant_id = '" + tenant + "'");
        }
    }

    private JsonNode saveCredential(String secret) throws Exception {
        return read(send(HttpMethod.PUT, url("/authority-credential"),
            "{\"clientId\":\"cliente\",\"clientSecret\":\"" + secret + "\"}"));
    }

    private JsonNode ask(String body) throws Exception {
        JsonNode request = create(url("/authority-requests"), body);
        asked = request.get("id").asString();
        return request;
    }

    private JsonNode latest() throws Exception {
        for (JsonNode request : fetch(url("/authority-requests"))) {
            if (asked.equals(request.get("id").asString())) {
                return request;
            }
        }
        throw new AssertionError("Pedido " + asked + " não está na lista");
    }

    /** Uma volta da fila abre o pedido; a seguinte pergunta e baixa. */
    private JsonNode askAndReceive(String body) throws Exception {
        ask(body);
        runWork(REQUEST);
        assertThat(latest().get("status").asString()).isEqualTo("WAITING");
        runWork(REQUEST);
        return latest();
    }

    private static String key(int number) {
        return AccessKey.generate(35, YearMonth.of(2027, 3), SUPPLIER, 55, 1, number, 1, 12345678).value();
    }

    private String purchaseWithKey(int number, String value) throws Exception {
        return register(company, purchase(String.valueOf(number), value, "2027-03-10")
            .replace("\"series\"", "\"accessKey\":\"" + key(number) + "\",\"series\"")).get("id").asString();
    }

    private static String credit(int number, String assessed, String steps) {
        return """
            {"origem":0,"documento":55,"chave":"%s","emissao":"2027-03-10T10:00:00-03:00","registro":"2027-03-10T10:01:00-03:00",
             "cbs":{"apurado":%s,"apropriacao":{%s,"utilizacao":{"naoUtilizado":{"saldoCredor":0}}}}}""".formatted(key(number), assessed, steps);
    }

    private static String statement(String kind, String period, String... entries) {
        return """
            {"tiqueteSolicitacao":"x","ni":"11222333","niConsumidor":"11222333000181","geradoEm":"2027-04-15T12:00:00Z",
             "apuracao":[{"pa":"%s","%s":[%s]}]}""".formatted(period, kind, String.join(",", entries));
    }

    // ------------------------------------------------------------------ credencial

    /** Guardar a credencial e pedir o extrato são permissões diferentes, e os dois gravam o token. */
    @Test
    void credentialAndRequestsAreSeparatePermissions() throws Exception {
        company = company(TAX_ID);
        role("Guarda credencial", "\"CREDENTIALS\":\"WRITE\"");
        role("Consulta Receita", "\"TAXES\":\"WRITE\"");
        var keeper = member("Gil Guarda", "Guarda credencial");
        var analyst = member("Ana Consulta", "Consulta Receita");
        String credential = "{\"clientId\":\"cliente\",\"clientSecret\":\"" + FakeAuthority.CLIENT_SECRET + "\"}";

        send(analyst, HttpMethod.PUT, url("/authority-credential"), credential).andExpect(status().isForbidden());
        send(keeper, HttpMethod.PUT, url("/authority-credential"), credential).andExpect(status().isOk());
        cancelWork("AUTHORITY_DAILY_CHECK");
        cancelWork(REQUEST);

        send(keeper, HttpMethod.POST, url("/authority-requests"), "{\"kind\":\"DEBITS\"}").andExpect(status().isForbidden());
        send(analyst, HttpMethod.POST, url("/authority-requests"), "{\"kind\":\"CREDITS\"}").andExpect(status().isAccepted());
        send(keeper, HttpMethod.DELETE, url("/authority-credential"), null).andExpect(status().isNoContent());
    }

    @Test
    void credentialIsTestedBeforeSavingAndNeverComesBack() throws Exception {
        company = company(TAX_ID);
        refused(404, "REC-001", HttpMethod.GET, url("/authority-credential"), null);
        refused(404, "REC-001", HttpMethod.POST, url("/authority-requests"), "{\"kind\":\"CREDITS\"}");

        assertThat(saveCredential("segredo-errado").get("code").asString()).isEqualTo("REC-002");
        refused(404, "REC-001", HttpMethod.GET, url("/authority-credential"), null);

        JsonNode saved = saveCredential(FakeAuthority.CLIENT_SECRET);
        assertThat(saved.get("clientId").asString()).isEqualTo("cliente");
        assertThat(saved.get("simulated").asBoolean()).isFalse();
        assertThat(saved.toString() + fetch(url("/authority-credential")) + fetch(url("/audit"))).doesNotContain(FakeAuthority.CLIENT_SECRET);
        try (var db = asOwner(); var rs = db.createStatement().executeQuery(
                "select encode(client_secret, 'escape') from authority_credential where tenant_id = '" + tenant + "'")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString(1)).doesNotContain(FakeAuthority.CLIENT_SECRET);
        }

        send(HttpMethod.DELETE, url("/authority-credential"), null).andExpect(status().isNoContent());
        refused(404, "REC-001", HttpMethod.GET, url("/authority-credential"), null);
    }

    @Test
    void credentialServesTheBranchAndNotAnotherOffice() throws Exception {
        connected();
        String branch = company("11222333000262");
        assertThat(fetch("/api/companies/" + branch + "/authority-credential").get("clientId").asString()).isEqualTo("cliente");

        var stranger = accountant(UUID.randomUUID());
        for (String path : List.of("/authority-credential", "/authority-requests", "/authority-comparison?type=PURCHASE")) {
            mvc.perform(MockMvcRequestBuilders.get(url(path)).with(stranger)).andExpect(status().isNotFound());
        }
    }

    // ------------------------------------------------------------------ extrato e crédito

    @Test
    void statementConfirmsOnlyTheCreditsAlreadyReleased() throws Exception {
        connected();
        String released = purchaseWithKey(1, "1000.00");
        String partial = purchaseWithKey(2, "1000.00");
        String waiting = purchaseWithKey(3, "1000.00");
        AUTHORITY.file("creditos", statement("creditos", "03/2027",
            credit(1, "104.00", "\"apropriado\":104.00"),
            credit(2, "104.00", "\"apropriado\":50.00,\"aApropriar\":54.00"),
            credit(3, "104.00", "\"aApropriar\":104.00")));

        JsonNode request = askAndReceive("{\"kind\":\"CREDITS\"}");
        assertThat(request.get("status").asString()).isEqualTo("DONE");
        assertThat(request.get("documents").asInt()).isEqualTo(3);
        assertThat(request.get("confirmedCredits").asInt()).isEqualTo(1);

        JsonNode credit = fetch("/api/documents/" + released).get("credit");
        assertThat(credit.get("status").asString()).isEqualTo("CONFIRMED");
        assertThat(credit.get("source").asString()).isEqualTo("TAX_AUTHORITY");
        assertThat(credit.get("period").asString()).isEqualTo("2027-03");
        amount(credit, "cbs", "104.00");
        amount(credit, "ibs", "1.00");
        for (String id : List.of(partial, waiting)) {
            assertThat(fetch("/api/documents/" + id).get("credit").get("status").asString()).isEqualTo("PENDING");
        }
        JsonNode month = fetch(period(company, "2027-03"));
        amount(month, "creditCbs", "104.00");

        // O mesmo extrato de novo não confirma duas vezes.
        assertThat(askAndReceive("{\"kind\":\"CREDITS\"}").get("confirmedCredits").asInt()).isZero();
        amount(fetch(period(company, "2027-03")), "creditCbs", "104.00");
    }

    /** O mês fechado não muda: o crédito que a Receita liberou depois entra no primeiro mês aberto. */
    @Test
    void creditReleasedAfterClosingGoesToTheOpenMonth() throws Exception {
        connected();
        String purchase = purchaseWithKey(1, "1000.00");
        close(company, "2027-03");
        AUTHORITY.file("creditos", statement("creditos", "03/2027", credit(1, "104.00", "\"apropriado\":104.00")));
        askAndReceive("{\"kind\":\"CREDITS\"}");
        assertThat(fetch("/api/documents/" + purchase).get("credit").get("period").asString()).isEqualTo("2027-04");
    }

    /** A Receita reconheceu menos do que a nota destaca: vale o dela, e o IBS acompanha. */
    @Test
    void authorityAmountPrevailsOverTheInvoice() throws Exception {
        connected();
        String purchase = purchaseWithKey(1, "1000.00");
        AUTHORITY.file("creditos", statement("creditos", "03/2027", credit(1, "52.00", "\"apropriado\":52.00")));
        askAndReceive("{\"kind\":\"CREDITS\"}");
        JsonNode credit = fetch("/api/documents/" + purchase).get("credit");
        amount(credit, "cbs", "52.00");
        amount(credit, "ibs", "0.50");
    }

    @Test
    void comparisonShowsWhatEachSideIsMissing() throws Exception {
        connected();
        assertThat(fetch(url("/authority-comparison?type=PURCHASE")).has("generatedAt")).as("nunca consultada").isFalse();
        purchaseWithKey(1, "1000.00");
        purchaseWithKey(2, "1000.00");
        purchaseWithKey(3, "1000.00");
        AUTHORITY.file("creditos", statement("creditos", "03/2027",
            credit(1, "104.00", "\"apropriado\":104.00"),
            // A nota e um evento dela na mesma chave: vale a soma.
            credit(2, "104.00", "\"aApropriar\":104.00"), credit(2, "6.00", "\"aApropriar\":6.00"),
            credit(9, "20.80", "\"aApropriar\":20.80")));
        askAndReceive("{\"kind\":\"CREDITS\"}");

        JsonNode all = fetch(url("/authority-comparison?type=PURCHASE"));
        assertThat(all.get("total").asInt()).isEqualTo(4);
        JsonNode counts = all.get("counts");
        for (String outcome : List.of("MATCHED", "DIFFERENT", "MISSING_HERE", "MISSING_THERE")) {
            assertThat(counts.get(outcome).asInt()).as(outcome).isEqualTo(1);
        }
        assertThat(only("MATCHED").get("accessKey").asString()).isEqualTo(key(1));
        amount(only("DIFFERENT"), "assessed", "110.00");
        amount(only("DIFFERENT"), "cbs", "104.00");
        assertThat(only("MISSING_HERE").get("accessKey").asString()).isEqualTo(key(9));
        assertThat(only("MISSING_HERE").has("documentId")).isFalse();
        assertThat(only("MISSING_THERE").get("accessKey").asString()).isEqualTo(key(3));

        // Registrada a que faltava, a conferência muda sem nova consulta.
        purchaseWithKey(9, "200.00");
        assertThat(fetch(url("/authority-comparison?type=PURCHASE")).get("counts").get("MATCHED").asInt()).isEqualTo(2);
    }

    private JsonNode only(String outcome) throws Exception {
        JsonNode items = fetch(url("/authority-comparison?type=PURCHASE&outcome=" + outcome)).get("items");
        assertThat(items.size()).as(outcome).isEqualTo(1);
        return items.get(0);
    }

    @Test
    void salesAreCheckedAgainstTheDebits() throws Exception {
        connected();
        String key = AccessKey.generate(35, YearMonth.of(2027, 3), TAX_ID, 55, 1, 7, 1, 12345678).value();
        register(company, sale("7", "1000.00", "2027-03-10").replace("\"series\"", "\"accessKey\":\"" + key + "\",\"series\""));
        AUTHORITY.file("debitos", statement("debitos", "03/2027", """
            {"origem":0,"documento":55,"chave":"%s","emissao":"2027-03-10T10:00:00-03:00",
             "cbs":{"apurado":104.00,"extinto":30.00,"pgtoAntecipado":4.00,"saldoDevedor":70.00}}""".formatted(key)));
        assertThat(askAndReceive("{\"kind\":\"DEBITS\"}").get("status").asString()).isEqualTo("DONE");
        JsonNode line = fetch(url("/authority-comparison?type=SALE")).get("items").get(0);
        assertThat(line.get("outcome").asString()).isEqualTo("MATCHED");
        amount(line, "settled", "34.00");
        amount(line, "pending", "70.00");
    }

    // ------------------------------------------------------------------ conversa com a Receita

    @Test
    void waitsWhileTheAuthorityIsStillWorking() throws Exception {
        connected();
        AUTHORITY.file("creditos", statement("creditos", "03/2027"));
        AUTHORITY.nextSituation("{\"situacao\":\"PENDENTE\"}");
        AUTHORITY.nextSituation("{\"situacao\":\"EM_PROCESSAMENTO\"}");
        ask("{\"kind\":\"CREDITS\"}");
        for (int i = 0; i < 3; i++) {
            runWork(REQUEST);
            assertThat(latest().get("status").asString()).isEqualTo("WAITING");
        }
        runWork(REQUEST);
        assertThat(latest().get("status").asString()).isEqualTo("DONE");
        assertThat(AUTHORITY.calls("/v2/creditos/11222333")).as("um pedido só").hasSize(1);
    }

    @Test
    void survivesTheAuthorityBeingDown() throws Exception {
        connected();
        AUTHORITY.file("creditos", statement("creditos", "03/2027"));
        ask("{\"kind\":\"CREDITS\"}");
        AUTHORITY.down(true);
        runWork(REQUEST);
        assertThat(latest().get("status").asString()).isEqualTo("REQUESTED");
        AUTHORITY.down(false);
        runWork(REQUEST);
        runWork(REQUEST);
        assertThat(latest().get("status").asString()).isEqualTo("DONE");
    }

    /** São dois tokens por hora: o mesmo serve a todos os pedidos, e só vencido ou revogado se troca. */
    @Test
    void reusesTheTokenUntilItExpires() throws Exception {
        connected();
        AUTHORITY.file("creditos", statement("creditos", "03/2027"));
        AUTHORITY.file("debitos", statement("debitos", "03/2027"));
        askAndReceive("{\"kind\":\"CREDITS\"}");
        askAndReceive("{\"kind\":\"DEBITS\"}");
        assertThat(AUTHORITY.calls("/token")).hasSize(1);

        CLOCK.set(APRIL_15.plusMinutes(59));
        askAndReceive("{\"kind\":\"CREDITS\"}");
        assertThat(AUTHORITY.calls("/token")).as("a dois minutos de vencer, renova").hasSize(2);

        CLOCK.set(APRIL_15.plusMinutes(70));
        AUTHORITY.revokeTokens();
        ask("{\"kind\":\"DEBITS\"}");
        runWork(REQUEST);
        assertThat(latest().get("status").asString()).as("recusado, pede outro token").isEqualTo("REQUESTED");
        runWork(REQUEST);
        assertThat(latest().get("status").asString()).isEqualTo("WAITING");
        assertThat(AUTHORITY.calls("/token")).hasSize(3);
    }

    @Test
    void stopsWhenTheCredentialWasRevoked() throws Exception {
        connected();
        AUTHORITY.revokeTokens();
        ask("{\"kind\":\"CREDITS\"}");
        runWork(REQUEST);
        assertThat(latest().get("status").asString()).isEqualTo("FAILED");
        assertThat(latest().get("errorCode").asString()).isEqualTo("REC-002");
        assertThat(latest().get("errorMessage").asString()).contains("recusou a credencial");
    }

    @Test
    void respectsTheDailyQuota() throws Exception {
        connected();
        AUTHORITY.file("creditos", statement("creditos", "03/2027"));
        String first = ask("{\"kind\":\"CREDITS\"}").get("id").asString();
        assertThat(ask("{\"kind\":\"CREDITS\"}").get("id").asString()).as("em andamento, volta o mesmo").isEqualTo(first);
        runWork(REQUEST);
        runWork(REQUEST);
        for (int i = 0; i < 3; i++) {
            askAndReceive("{\"kind\":\"CREDITS\"}");
        }
        refused(422, "REC-004", HttpMethod.POST, url("/authority-requests"), "{\"kind\":\"CREDITS\"}");
        ask("{\"kind\":\"DEBITS\"}");

        CLOCK.set(APRIL_15.plusDays(1));
        ask("{\"kind\":\"CREDITS\"}");
    }

    @Test
    void asksForTheStatementEveryDay() throws Exception {
        company = company(TAX_ID);
        saveCredential(FakeAuthority.CLIENT_SECRET);
        JsonNode requests = fetch(url("/authority-requests"));
        assertThat(requests.size()).as("guardar a credencial já pede compras e vendas").isEqualTo(2);
        assertThat(requests.get(0).get("status").asString()).isEqualTo("REQUESTED");
        runWork("AUTHORITY_DAILY_CHECK");
        assertThat(fetch(url("/authority-requests")).size()).as("ainda em andamento, não pede outro").isEqualTo(2);

        AUTHORITY.file("creditos", statement("creditos", "03/2027"));
        AUTHORITY.file("debitos", statement("debitos", "03/2027"));
        runWork(REQUEST);
        runWork(REQUEST);
        CLOCK.set(APRIL_15.plusDays(1));
        runWork("AUTHORITY_DAILY_CHECK");
        requests = fetch(url("/authority-requests"));
        assertThat(requests.size()).isEqualTo(4);
        assertThat(requests.get(0).get("requestedBy").asString()).isEqualTo("system");
        try (var db = asOwner(); var rs = db.createStatement().executeQuery("""
                select attempts, run_after between now() + interval '5 hours' and now() + interval '31 hours'
                  from scheduled_work where kind = 'AUTHORITY_DAILY_CHECK' and tenant_id = '%s'""".formatted(tenant))) {
            assertThat(rs.next()).as("continua agendado").isTrue();
            assertThat(rs.getInt(1)).as("rodar todo dia não conta como tentativa").isZero();
            assertThat(rs.getBoolean(2)).isTrue();
        }
    }

    // ------------------------------------------------------------------ DARF

    @Test
    void paymentSlipComesWithPixAndAmounts() throws Exception {
        connected();
        AUTHORITY.file("pcont", """
            {"tiqueteSolicitacao":"x","cdRetorno":"DARF_GERADO",
             "darf":{"chavePIX":"00020126pix","codigoBarras":"85800000000","linkDarfPDF":"https://exemplo.gov.br/darf.pdf"},
             "informacoesPagamento":{"dataMaximaPagamento":"2027-04-20","valorDarfPrincipal":100.00,"valorDarfMulta":1.50,
                                     "valorDarfJuros":0.50,"valorDarfTotal":102.00}}""");
        JsonNode request = askAndReceive("{\"kind\":\"PAYMENT_SLIP\",\"period\":\"2027-03\"}");
        JsonNode slip = request.get("slip");
        assertThat(slip.get("pixCode").asString()).isEqualTo("00020126pix");
        assertThat(slip.get("payUntil").asString()).isEqualTo("2027-04-20");
        amount(slip, "total", "102.00");
        assertThat(AUTHORITY.calls("/v2/pcont/").getFirst().body())
            .isEqualTo("{\"urlRetorno\":\"\",\"pa\":\"03/2027\",\"opcaoPagamento\":\"PAGAMENTO_TOTAL\"}");

        askAndReceive("{\"kind\":\"PAYMENT_SLIP\",\"period\":\"2027-03\",\"amount\":50.00}");
        assertThat(AUTHORITY.calls("/v2/pcont/").getLast().body())
            .contains("\"opcaoPagamento\":\"PAGAMENTO_PARCIAL\"").contains("\"valorDarfParcial\":50.00");
    }

    @Test
    void paymentSlipRefusalKeepsTheAuthorityWords() throws Exception {
        connected();
        refused(422, "REC-006", HttpMethod.POST, url("/authority-requests"), "{\"kind\":\"PAYMENT_SLIP\"}");
        refused(422, "REC-006", HttpMethod.POST, url("/authority-requests"), "{\"kind\":\"PAYMENT_SLIP\",\"period\":\"2027-02\"}");
        refused(422, "REC-006", HttpMethod.POST, url("/authority-requests"), "{\"kind\":\"PAYMENT_SLIP\",\"period\":\"2027-05\"}");

        AUTHORITY.nextSituation("{\"situacao\":\"ERRO\",\"codigoErro\":\"PA_SEM_SALDO_DEVEDOR\",\"mensagemErro\":\"Não há saldo devedor.\"}");
        JsonNode request = askAndReceive("{\"kind\":\"PAYMENT_SLIP\",\"period\":\"2027-03\"}");
        assertThat(request.get("status").asString()).isEqualTo("FAILED");
        assertThat(request.get("errorCode").asString()).isEqualTo("PA_SEM_SALDO_DEVEDOR");
        assertThat(request.get("errorMessage").asString()).isEqualTo("Não há saldo devedor.");

        AUTHORITY.nextOpening(400, "{\"codigoErro\":\"REQUISICAO_INVALIDA\",\"mensagemErro\":\"PA inválido.\"}");
        ask("{\"kind\":\"PAYMENT_SLIP\",\"period\":\"2027-03\"}");
        runWork(REQUEST);
        assertThat(latest().get("errorMessage").asString()).isEqualTo("PA inválido.");
    }
}
