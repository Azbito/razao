package dev.azbito.razao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;

/** Permissão por usuário: pela API e, como a aplicação, direto no banco. */
class AccessIT extends IntegrationTest {

    private static final String FIRST = "11222333000181";
    private static final String SECOND = "11444777000161";

    @Test
    void newcomerSeesNothingUntilReleased() throws Exception {
        company(FIRST);
        var newcomer = user(tenant, "offline_access", "Nina Nova");

        JsonNode me = read(send(newcomer, HttpMethod.GET, "/api/me", null).andExpect(status().isOk()));
        assertThat(me.get("pending").asBoolean()).isTrue();
        assertThat(read(send(newcomer, HttpMethod.GET, "/api/companies", null)).get("code").asString()).isEqualTo("AUT-004");
        assertThat(byName(fetch("/api/team/members"), "Nina Nova").has("roleId")).isFalse();
    }

    /** Os papéis antigos do Keycloak deixaram de dar acesso. */
    @Test
    void formerRealmRolesGrantNothing() throws Exception {
        send(user(tenant, "ACCOUNTANT", "Ana Antiga"), HttpMethod.GET, "/api/companies", null).andExpect(status().isForbidden());
    }

    @Test
    void onlyReleasedCompaniesExist() throws Exception {
        String first = company(FIRST);
        String second = company(SECOND);
        String hidden = register(second, sale("1", "100.00", "2027-03-10")).get("id").asString();
        var clerk = member("Caio Contador", "Contador", "11222333");

        JsonNode list = read(send(clerk, HttpMethod.GET, "/api/companies", null).andExpect(status().isOk()));
        assertThat(list).hasSize(1);
        assertThat(list.get(0).get("id").asString()).isEqualTo(first);
        for (String url : new String[] {"/api/companies/" + second, "/api/companies/" + second + "/documents",
            "/api/companies/" + second + "/journal-entries?from=2027-03-01&to=2027-03-31", "/api/companies/" + second + "/audit",
            "/api/documents/" + hidden}) {
            send(clerk, HttpMethod.GET, url, null).andExpect(status().isNotFound());
        }
        send(clerk, HttpMethod.POST, "/api/companies/" + second + "/documents", sale("2", "1.00", "2027-03-10"))
            .andExpect(status().isNotFound());
        send(clerk, HttpMethod.POST, "/api/documents/" + hidden + "/cancellation", "{\"reason\":\"não é minha\"}")
            .andExpect(status().isNotFound());
        // Cadastrar empresa de outra raiz criaria algo que a própria pessoa não veria.
        send(clerk, HttpMethod.POST, "/api/companies", """
            {"taxId":"12345678000195","legalName":"Outra","state":"SP","cityCode":3554003,"regime":"REGULAR"}
            """).andExpect(status().isForbidden());
    }

    @Test
    void eachRoleWritesOnlyItsOwnAreas() throws Exception {
        String company = company(FIRST);
        role("Só documentos", "\"DOCUMENTS\":\"WRITE\"");
        role("Só apuração", "\"TAXES\":\"WRITE\"");
        role("Só contabilidade", "\"ACCOUNTING\":\"WRITE\"");
        role("Só cadastro", "\"COMPANIES\":\"WRITE\"");
        var typist = member("Davi Digita", "Só documentos");
        var closer = member("Fábia Fecha", "Só apuração");
        var bookkeeper = member("Lucas Lança", "Só contabilidade");
        var registrar = member("Rita Cadastra", "Só cadastro");

        String document = read(send(typist, HttpMethod.POST, documents(company), sale("1", "100.00", "2027-03-10"))
            .andExpect(status().isCreated())).get("id").asString();
        awaitEntries(company, "2027-03", 1);
        forbidden(typist, HttpMethod.POST, period(company, "2027-03") + "/close", null);

        send(closer, HttpMethod.POST, period(company, "2027-03") + "/close", null).andExpect(status().is2xxSuccessful());
        send(closer, HttpMethod.POST, period(company, "2027-03") + "/reopen", "{\"reason\":\"conferir de novo\"}")
            .andExpect(status().is2xxSuccessful());
        forbidden(closer, HttpMethod.POST, documents(company), sale("2", "1.00", "2027-03-10"));

        String entry = read(send(bookkeeper, HttpMethod.POST, "/api/companies/" + company + "/journal-entries", """
            {"postedOn":"2027-04-02","memo":"Ajuste","lines":[
              {"account":"1.1.1.01","side":"D","amount":10.00},{"account":"2.3.1.01","side":"C","amount":10.00}]}
            """).andExpect(status().is2xxSuccessful())).get("id").asString();
        send(bookkeeper, HttpMethod.POST, "/api/journal-entries/" + entry + "/reversal", "{\"postedOn\":\"2027-04-03\",\"reason\":\"engano meu\"}")
            .andExpect(status().is2xxSuccessful());
        forbidden(bookkeeper, HttpMethod.POST, "/api/documents/" + document + "/cancellation", "{\"reason\":\"não posso\"}");

        send(registrar, HttpMethod.PUT, "/api/companies/" + company, """
            {"legalName":"Mercadinho Novo","state":"SP","cityCode":3554003,"regime":"REGULAR"}
            """).andExpect(status().isOk());
        forbidden(registrar, HttpMethod.GET, documents(company), null);

        send(typist, HttpMethod.POST, "/api/documents/" + document + "/cancellation", "{\"reason\":\"digitada errada\"}")
            .andExpect(status().is2xxSuccessful());
    }

    @Test
    void logoAndSimplifiedRateNeedTheirOwnAreas() throws Exception {
        String company = company(FIRST, "SIMPLIFIED");
        role("Só apuração", "\"TAXES\":\"WRITE\"");
        role("Só cadastro", "\"COMPANIES\":\"WRITE\"");
        var closer = member("Fábia Fecha", "Só apuração");
        var registrar = member("Rita Cadastra", "Só cadastro");
        String rates = "/api/companies/" + company + "/simplified-rates/2027-03";
        String body = "{\"rates\":[{\"activityCode\":\"01\",\"totalRate\":7.3,\"cbsRate\":0.77,\"ibsRate\":0.05}]}";
        var logo = new MockMultipartFile("file", "logo.png", "image/png",
            new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 0});

        forbidden(registrar, HttpMethod.PUT, rates, body);
        send(closer, HttpMethod.PUT, rates, body).andExpect(status().isOk());
        mvc.perform(multipart(HttpMethod.PUT, "/api/companies/" + company + "/logo").file(logo).with(closer))
            .andExpect(status().isForbidden());
        mvc.perform(multipart(HttpMethod.PUT, "/api/companies/" + company + "/logo").file(logo).with(registrar))
            .andExpect(status().isOk());
    }

    @Test
    void onlyTheAdministratorManagesTheTeam() throws Exception {
        company(FIRST);
        var clerk = member("Caio Contador", "Contador");
        String self = byName(fetch("/api/team/members"), "Caio Contador").get("id").asString();

        forbidden(clerk, HttpMethod.GET, "/api/team/members", null);
        forbidden(clerk, HttpMethod.POST, "/api/team/roles", "{\"name\":\"Chefe\",\"administrator\":true,\"permissions\":{}}");
        forbidden(clerk, HttpMethod.PUT, "/api/team/members/" + self, "{\"allCompanies\":true,\"taxIdRoots\":[]}");

        // Função de administrador dada pela tela vale sem papel no Keycloak, mas não sobre si mesmo.
        var boss = member("Bia Chefe", "Administrador");
        String own = byName(fetch("/api/team/members"), "Bia Chefe").get("id").asString();
        send(boss, HttpMethod.GET, "/api/team/members", null).andExpect(status().isOk());
        assertThat(read(send(boss, HttpMethod.PUT, "/api/team/members/" + own, "{\"allCompanies\":true,\"taxIdRoots\":[]}"))
            .get("code").asString()).isEqualTo("EQP-005");

        // Outro escritório não alcança esta equipe.
        send(accountant(UUID.randomUUID()), HttpMethod.PUT, "/api/team/members/" + self, "{\"allCompanies\":true,\"taxIdRoots\":[]}")
            .andExpect(status().isNotFound());
    }

    @Test
    void theDatabaseEnforcesItWithoutTheApi() throws Exception {
        company(FIRST);
        company(SECOND);
        member("Aldo Auditor", "Auditor", "11222333");
        String userId = "user-" + "Aldo Auditor".hashCode();

        try (var db = asApplication()) {
            setting(db, "app.tenant_id", tenant.toString());
            // Sem dizer quem é: nada.
            assertThat(count(db, "company")).isZero();

            setting(db, "app.user_id", userId);
            assertThat(count(db, "company")).isEqualTo(1);
            refusedByPolicy(db, "update company set legal_name = 'adulterada'");
            refusedByPolicy(db, "insert into office_role (id, tenant_id, name, administrator) values (gen_random_uuid(), '"
                + tenant + "', 'Invasor', true)");
            refusedByPolicy(db, "insert into office_member (id, tenant_id, user_id, name, all_companies) values (gen_random_uuid(), '"
                + tenant + "', '" + userId + "-2', 'x', true)");
            assertThat(change(db, "update office_member set all_companies = true where user_id = '" + userId + "'")).isZero();
            assertThat(change(db, "delete from office_member")).isZero();
            assertThat(count(db, "company")).isEqualTo(1);

            setting(db, "app.user_id", "ninguém");
            assertThat(count(db, "company")).isZero();
        }
    }

    private static String documents(String company) {
        return "/api/companies/" + company + "/documents";
    }

    private void forbidden(RequestPostProcessor who, HttpMethod method, String url, String body) throws Exception {
        send(who, method, url, body).andExpect(status().isForbidden());
    }

    private static void setting(Connection db, String name, String value) throws SQLException {
        try (var statement = db.prepareStatement("select set_config(?, ?, false)")) {
            statement.setString(1, name);
            statement.setString(2, value);
            statement.execute();
        }
    }

    private static long count(Connection db, String table) throws SQLException {
        try (var rows = db.createStatement().executeQuery("select count(*) from " + table)) {
            rows.next();
            return rows.getLong(1);
        }
    }

    private static int change(Connection db, String sql) throws SQLException {
        try (var statement = db.createStatement()) {
            return statement.executeUpdate(sql);
        }
    }

    private static void refusedByPolicy(Connection db, String sql) {
        assertThatThrownBy(() -> change(db, sql)).isInstanceOf(SQLException.class).hasMessageContaining("row-level security");
    }
}
