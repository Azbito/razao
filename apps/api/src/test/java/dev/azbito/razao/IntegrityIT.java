package dev.azbito.razao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.JsonNode;

/** Quem vê, quem altera e o que não se altera: escritório, papel, razão imutável e trilha. */
class IntegrityIT extends IntegrationTest {

    private static final String TAX_ID = "11222333000181";

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping mappings;

    @Test
    void officeDoesNotSeeAnotherOffice() throws Exception {
        String company = company("12ABC34501DE35");
        var stranger = accountant(UUID.randomUUID());

        refusedTo(stranger, "/api/companies/" + company);
        refusedTo(stranger, period(company, "2027-03"));
        refusedTo(stranger, "/api/companies/" + company + "/trial-balance?from=2027-03-01&to=2027-03-31");
        assertThat(read(mvc.perform(get("/api/companies").with(stranger))).size()).isZero();
        assertThat(fetch("/api/companies").size()).isEqualTo(1);
    }

    private void refusedTo(org.springframework.test.web.servlet.request.RequestPostProcessor who, String url) throws Exception {
        mvc.perform(get(url).with(who)).andExpect(status().isNotFound());
    }

    /**
     * Toda tabela com dados de escritório tem RLS ligado e forçado. A lista vem do banco: tabela nova
     * sem a trava deixa este teste vermelho.
     */
    @Test
    void everyOfficeTableIsProtectedByTheDatabase() throws Exception {
        try (var db = asOwner(); var rs = db.createStatement().executeQuery("""
                select c.relname, c.relrowsecurity and (c.relforcerowsecurity or c.relname = 'event_publication')
                       and exists (select 1 from pg_policy p where p.polrelid = c.oid) as protected
                  from pg_class c join pg_namespace n on n.oid = c.relnamespace
                 where n.nspname = 'public' and c.relkind = 'r'
                   and exists (select 1 from pg_attribute a where a.attrelid = c.oid and not a.attisdropped
                                  and a.attname = 'tenant_id')
                """)) {
            var unprotected = new ArrayList<String>();
            int tables = 0;
            while (rs.next()) {
                tables++;
                if (!rs.getBoolean("protected")) {
                    unprotected.add(rs.getString("relname"));
                }
            }
            assertThat(tables).isGreaterThan(10);
            assertThat(unprotected).isEmpty();
        }
    }

    /** Sem escritório na sessão nenhuma tabela devolve linha, mesmo com dados gravados. */
    @Test
    void withoutOfficeTheApplicationReadsNothing() throws Exception {
        String company = company(TAX_ID);
        register(company, sale("1", "100.00", "2027-03-10"));
        awaitEntries(company, "2027-03", 1);
        close(company, "2027-03");
        try (var db = asApplication()) {
            for (String table : List.of("company", "tax_document", "tax_document_item", "journal_entry", "journal_entry_line",
                    "tax_period_closing", "tax_period_closing_company", "audit_log", "invoice", "invoice_settings",
                    "invoice_profile", "office_role", "office_member")) {
                assertThat(count(db, table)).as(table).isZero();
            }
        }
    }

    /** O auditor lê tudo e não grava nada. As rotas vêm do Spring: rota nova que escape fica vermelha aqui. */
    @Test
    void auditorOnlyReads() throws Exception {
        String company = company(TAX_ID);
        var auditor = member("Rui Auditor", "Auditor");
        mvc.perform(get("/api/companies/" + company).with(auditor)).andExpect(status().isOk());

        int checked = 0;
        for (var mapping : mappings.getHandlerMethods().keySet()) {
            for (String pattern : mapping.getPatternValues()) {
                for (RequestMethod method : mapping.getMethodsCondition().getMethods()) {
                    if (!pattern.startsWith("/api/") || method == RequestMethod.GET) {
                        continue;
                    }
                    String url = pattern.replace("{period}", "2027-03").replaceAll("\\{[^}]+}", company);
                    int code = mvc.perform(multipart(HttpMethod.valueOf(method.name()), url)
                        .file(new MockMultipartFile("file", new byte[] {1})).with(auditor)).andReturn().getResponse().getStatus();
                    assertThat(code).as("%s %s", method, pattern).isEqualTo(403);
                    checked++;
                }
            }
        }
        assertThat(checked).isGreaterThan(12);
    }

    @Test
    void ledgerCannotBeChangedEvenByTheApplicationUser() throws Exception {
        String company = company(TAX_ID);
        String document = register(company, sale("1", "100.00", "2027-03-10")).get("id").asString();
        awaitEntries(company, "2027-03", 1);
        String entry = entries(company, "2027-03").get("items").get(0).get("id").asString();
        close(company, "2027-03");

        try (var db = asApplication()) {
            db.createStatement().execute("select set_config('app.tenant_id', '" + tenant + "', false), set_config('app.system', 'on', false)");
            assertThat(count(db, "journal_entry")).as("o escritório está ligado").isPositive();

            blocked(db, "permission denied", "update journal_entry set memo = 'adulterado'");
            blocked(db, "permission denied", "delete from journal_entry");
            blocked(db, "permission denied", "delete from audit_log");
            blocked(db, "permission denied", "delete from tax_period_closing");
            blocked(db, "não pode ser alterado", "update tax_document set cbs = 0 where id = '" + document + "'");
            blocked(db, "não pode ser alterado", "update tax_period_closing set debit_cbs = 0");
            // Par balanceado acrescentado depois: fecha débito com crédito, mas muda o lançamento.
            blocked(db, "não recebe partida nova", """
                insert into journal_entry_line (id, tenant_id, entry_id, account_code, side, amount)
                values (gen_random_uuid(), '%1$s', '%2$s', '1.1.1.01', 'D', 5), (gen_random_uuid(), '%1$s', '%2$s', '2.3.1.01', 'C', 5)
                """.formatted(tenant, entry));
        }
    }

    @Test
    void auditTrailTellsWhoDidWhat() throws Exception {
        String company = company(TAX_ID);
        String document = register(company, sale("1", "100.00", "2027-03-10")).get("id").asString();
        send(member("Beto Sócio", "Contador"), HttpMethod.POST, "/api/documents/" + document + "/cancellation",
            "{\"reason\":\"digitada errada\"}").andExpect(status().isOk());

        JsonNode trail = fetch("/api/companies/" + company + "/audit?recordId=" + document).get("items");
        assertThat(trail.size()).isEqualTo(2);
        assertThat(trail.get(0).get("userName").asString()).isEqualTo("Beto Sócio");
        assertThat(trail.get(0).get("changes").get("status").get(1).asString()).isEqualTo("CANCELLED");
        assertThat(trail.get(1).get("userName").asString()).isEqualTo("Ana Contadora");
        assertThat(trail.get(1).get("operation").asString()).isEqualTo("INSERT");
    }

    /** O saldo que vem dos meses anteriores faz parte do balancete. */
    @Test
    void trialBalanceCarriesTheOpeningBalance() throws Exception {
        String company = company(TAX_ID);
        register(company, sale("1", "1000.00", "2027-03-10"));
        register(company, sale("2", "100.00", "2027-04-10"));
        awaitEntries(company, "2027-03", 1);
        awaitEntries(company, "2027-04", 1);

        JsonNode april = fetch("/api/companies/" + company + "/trial-balance?from=2027-04-01&to=2027-04-30");
        for (JsonNode line : april.get("accounts")) {
            if ("1.1.2.01".equals(line.get("account").asString())) {
                amount(line, "openingBalance", "1105.00");
                amount(line, "debits", "110.50");
                amount(line, "closingBalance", "1215.50");
                return;
            }
        }
        throw new AssertionError("Clientes não está no balancete");
    }

    @Test
    void systemEntriesAreReversedAtTheirSource() throws Exception {
        String company = company(TAX_ID);
        register(company, sale("1", "1000.00", "2027-03-10"));
        awaitEntries(company, "2027-03", 1);
        String entry = entries(company, "2027-03").get("items").get(0).get("id").asString();
        refused(422, "CTB-010", HttpMethod.POST, "/api/journal-entries/" + entry + "/reversal",
            "{\"postedOn\":\"2027-03-11\",\"reason\":\"estorno solto\"}");

        String entries = "/api/companies/" + company + "/journal-entries";
        String manual = """
            {"postedOn":"%s","memo":"Aporte","lines":[{"account":"1.1.1.01","side":"D","amount":100.00},{"account":"2.3.1.01","side":"C","amount":100.00}]}
            """;
        String id = create(entries, manual.formatted("2027-03-20")).get("id").asString();
        refused(422, "CTB-012", HttpMethod.POST, "/api/journal-entries/" + id + "/reversal",
            "{\"postedOn\":\"2027-03-11\",\"reason\":\"antes do original\"}");
        refused(422, "CTB-014", HttpMethod.POST, entries, manual.formatted("2027-04-20"));
        close(company, "2027-03");
        refused(422, "APU-004", HttpMethod.POST, entries, manual.formatted("2027-03-21"));
        create("/api/journal-entries/" + id + "/reversal", "{\"postedOn\":\"2027-04-02\",\"reason\":\"devolvido em abril\"}");
    }

    private static int count(Connection db, String table) throws SQLException {
        try (var rs = db.createStatement().executeQuery("select count(*) from " + table)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static void blocked(Connection db, String message, String sql) {
        assertThatThrownBy(() -> db.createStatement().executeUpdate(sql)).as(sql).isInstanceOf(SQLException.class)
            .hasMessageContaining(message);
    }
}
