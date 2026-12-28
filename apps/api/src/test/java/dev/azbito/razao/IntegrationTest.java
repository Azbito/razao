package dev.azbito.razao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import dev.azbito.razao.fiscal.internal.calculator.CalculationRequest;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResponse;
import dev.azbito.razao.fiscal.internal.calculator.TaxCalculatorApi;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway;
import dev.azbito.razao.invoicing.internal.nfse.ServiceInvoiceGateway;
import dev.azbito.razao.platform.jobs.WorkRunner;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base dos testes com PostgreSQL, Kafka e S3 de verdade (Testcontainers). Os contêineres sobem uma
 * vez e servem a todas as classes. Cada teste usa um escritório novo, e o RLS separa os dados.
 * <p>
 * Simulados: a calculadora da Receita, que aqui aplica as alíquotas que recebeu, e o relógio, que
 * começa em 15/04/2027 (março de 2027 é o primeiro mês com CBS e IBS cobrados, e já terminou). A SEFAZ
 * e o sistema nacional da NFS-e são os simulados do próprio Razão, que aqui também caem e perdem respostas
 * ({@link FlakySefaz}, {@link FlakySefin}). A Receita responde por HTTP, de um servidor de mentira ({@link FakeAuthority}).
 */
@SpringBootTest
@AutoConfigureMockMvc
abstract class IntegrationTest {

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine")
        .withInitScript("db/init-roles.sql");
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.0");
    /** Faz o papel do Cloudflare R2 (mesma API S3). A Chainguard compila a versão aberta da MinIO. */
    static final MinIOContainer MINIO = new MinIOContainer(
        DockerImageName.parse("cgr.dev/chainguard/minio:latest").asCompatibleSubstituteFor("minio/minio"));

    static {
        org.testcontainers.lifecycle.Startables.deepStart(POSTGRES, KAFKA, MINIO).join();
    }

    static final MovableClock CLOCK = new MovableClock();
    static final OffsetDateTime APRIL_15 = OffsetDateTime.parse("2027-04-15T12:00:00-03:00");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        // Aplicação como razao_app (sujeito a RLS); Flyway como dono do schema.
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", () -> "razao_app");
        r.add("spring.datasource.password", () -> "razao_app");
        r.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        r.add("spring.flyway.user", POSTGRES::getUsername);
        r.add("spring.flyway.password", POSTGRES::getPassword);
        r.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        r.add("razao.events.resubmission.enabled", () -> "false");
        r.add("razao.work.enabled", () -> "false"); // a fila anda quando o teste chama runWork()
        r.add("razao.secrets.key", () -> "dGVzdGUtdGVzdGUtdGVzdGUtdGVzdGUtdGVzdGUtMDE=");
        r.add("razao.tax-authority.mode", () -> "live");
        r.add("razao.tax-authority.base-url", () -> AUTHORITY.url() + "/v2/");
        r.add("razao.tax-authority.token-url", () -> AUTHORITY.url() + "/token");
        r.add("razao.storage.endpoint", MINIO::getS3URL);
        r.add("razao.storage.access-key", MINIO::getUserName);
        r.add("razao.storage.secret-key", MINIO::getPassword);
        r.add("razao.storage.create-bucket", () -> "true");
    }

    @Autowired
    MockMvc mvc;

    @MockitoBean
    TaxCalculatorApi calculator;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @TestBean
    Clock clock;

    static Clock clock() {
        return CLOCK;
    }

    static final FlakySefaz SEFAZ = new FlakySefaz(CLOCK);
    static final FakeAuthority AUTHORITY = new FakeAuthority();

    @TestBean
    SefazGateway sefazGateway;

    static SefazGateway sefazGateway() {
        return SEFAZ;
    }

    static final FlakySefin SEFIN = new FlakySefin(CLOCK);

    @TestBean
    ServiceInvoiceGateway serviceInvoiceGateway;

    static ServiceInvoiceGateway serviceInvoiceGateway() {
        return SEFIN;
    }

    @Autowired
    WorkRunner work;

    final JsonMapper json = JsonMapper.builder().build();
    final UUID tenant = UUID.randomUUID();

    @BeforeEach
    void simulated() {
        CLOCK.set(APRIL_15);
        SEFAZ.reset();
        SEFIN.reset();
        AUTHORITY.reset();
        given(calculator.calculateStandardRegime(any())).willAnswer(inv -> ResponseEntity.ok()
            .header("x-warning-dados-simulados", "1")
            .body(calculate(inv.getArgument(0))));
        given(calculator.cities(anyString())).willReturn(List.of());
    }

    static final class MovableClock extends Clock {

        private volatile Instant now = Instant.now();

        void set(OffsetDateTime time) {
            now = time.toInstant();
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now, zone);
        }
    }

    // ------------------------------------------------------------------ pedidos

    static RequestPostProcessor accountant(UUID tenant) {
        return user(tenant, "ADMIN", "Ana Contadora");
    }

    static RequestPostProcessor user(UUID tenant, String role, String name) {
        return jwt().jwt(j -> j.subject("user-" + name.hashCode()).claim("tenant_id", tenant.toString()).claim("name", name))
            .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    /**
     * Alguém sem papel no Keycloak, liberado pelo cadastro do Razão.
     *
     * @param role  função do escritório (as de fábrica ou uma criada antes)
     * @param roots raízes de CNPJ liberadas; nenhuma significa todas as empresas
     */
    RequestPostProcessor member(String name, String role, String... roots) throws Exception {
        var who = user(tenant, "offline_access", name);
        send(who, HttpMethod.GET, "/api/me", null).andExpect(status().isOk());
        String roleId = byName(fetch("/api/team/roles"), role).get("id").asString();
        String memberId = byName(fetch("/api/team/members"), name).get("id").asString();
        String list = roots.length == 0 ? "" : "\"" + String.join("\",\"", roots) + "\"";
        send(HttpMethod.PUT, "/api/team/members/" + memberId,
            "{\"roleId\":\"%s\",\"allCompanies\":%s,\"taxIdRoots\":[%s]}".formatted(roleId, roots.length == 0, list))
            .andExpect(status().isNoContent());
        return who;
    }

    /** @param permissions corpo do mapa, como {@code "DOCUMENTS":"WRITE"} */
    void role(String name, String permissions) throws Exception {
        create("/api/team/roles", "{\"name\":\"%s\",\"administrator\":false,\"permissions\":{%s}}".formatted(name, permissions));
    }

    static JsonNode byName(JsonNode list, String name) {
        for (JsonNode item : list) {
            if (name.equals(item.get("name").asString())) {
                return item;
            }
        }
        throw new AssertionError("não achei " + name + " em " + list);
    }

    ResultActions send(HttpMethod method, String url, String body) throws Exception {
        return send(accountant(tenant), method, url, body);
    }

    ResultActions send(RequestPostProcessor who, HttpMethod method, String url, String body) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(method, url).with(who);
        return mvc.perform(body == null ? request : request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    JsonNode fetch(String url) throws Exception {
        return read(send(HttpMethod.GET, url, null).andExpect(status().isOk()));
    }

    JsonNode create(String url, String body) throws Exception {
        return read(send(HttpMethod.POST, url, body).andExpect(status().is2xxSuccessful()));
    }

    /** Confere o status e o código do erro. */
    JsonNode refused(int status, String code, HttpMethod method, String url, String body) throws Exception {
        JsonNode error = read(send(method, url, body));
        assertThat(error.path("code").asString()).as("%s %s: %s", method, url, error).isEqualTo(code);
        assertThat(error.path("status").asInt()).isEqualTo(status);
        return error;
    }

    // ------------------------------------------------------------------ cadastro e documentos

    String company(String taxId) throws Exception {
        return company(taxId, "REGULAR");
    }

    String company(String taxId, String regime) throws Exception {
        return create("/api/companies", """
            {"taxId":"%s","legalName":"Mercadinho Tatuí","state":"SP","cityCode":3554003,"regime":"%s"}
            """.formatted(taxId, regime)).get("id").asString();
    }

    static String sale(String number, String value, String day) {
        return document("SALE", number, value, day, "");
    }

    static String purchase(String number, String value, String day) {
        return document("PURCHASE", number, value, day,
            ",\"counterparty\":{\"taxId\":\"12.345.678/0001-95\",\"name\":\"Cerealista Paulista\"}");
    }

    static String document(String type, String number, String value, String day, String extra) {
        return """
            {"type":"%s","model":"55","series":"1","number":"%s","issuedAt":"%sT10:00:00-03:00",
             "items":[{"description":"Arroz tipo 1","commodityCode":"10063021","taxSituation":"000","taxClassification":"000001",
                       "quantity":10,"unit":"KG","amount":%s}]%s}
            """.formatted(type, number, day, value, extra);
    }

    JsonNode register(String company, String document) throws Exception {
        return create("/api/companies/" + company + "/documents", document);
    }

    JsonNode confirmCredit(String company, String period, String... documents) throws Exception {
        return create("/api/companies/" + company + "/credit-confirmations",
            "{\"period\":\"%s\",\"documentIds\":[%s]}".formatted(period, "\"" + String.join("\",\"", documents) + "\""));
    }

    // ------------------------------------------------------------------ apuração e contabilidade

    static String period(String company, String period) {
        return "/api/companies/" + company + "/tax-periods/" + period;
    }

    JsonNode close(String company, String period) throws Exception {
        return create(period(company, period) + "/close", null);
    }

    static void amount(JsonNode node, String field, String expected) {
        assertThat(node.get(field).decimalValue()).as(field).isEqualByComparingTo(expected);
    }

    JsonNode entries(String company, String month) throws Exception {
        var m = YearMonth.parse(month);
        return fetch("/api/companies/" + company + "/journal-entries?from=" + m.atDay(1) + "&to=" + m.atEndOfMonth());
    }

    /** A contabilidade é assíncrona: espera chegar ao número de lançamentos do mês. */
    void awaitEntries(String company, String month, int expected) {
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
            assertThat(entries(company, month).get("total").asInt()).isEqualTo(expected));
    }

    /** Saldo final da conta no mês; zero se ela não teve movimento. */
    BigDecimal balance(String company, String month, String account) throws Exception {
        var m = YearMonth.parse(month);
        JsonNode sheet = fetch("/api/companies/" + company + "/trial-balance?from=" + m.atDay(1) + "&to=" + m.atEndOfMonth());
        assertThat(sheet.get("balanced").asBoolean()).isTrue();
        for (JsonNode line : sheet.get("accounts")) {
            if (account.equals(line.get("account").asString())) {
                return line.get("closingBalance").decimalValue();
            }
        }
        return BigDecimal.ZERO;
    }

    /** Faz vencer tudo o que este escritório tem na fila e roda uma vez. */
    void runWork() throws SQLException {
        runWork("%");
    }

    /** O mesmo, só com um tipo de trabalho. */
    void runWork(String kind) throws SQLException {
        changeWork("update scheduled_work set run_after = now() - interval '1 second' where tenant_id = ? and kind like ?", kind);
        work.runDue();
    }

    void cancelWork(String kind) throws SQLException {
        changeWork("delete from scheduled_work where tenant_id = ? and kind like ?", kind);
    }

    private void changeWork(String sql, String kind) throws SQLException {
        try (var db = asOwner(); var change = db.prepareStatement(sql)) {
            change.setObject(1, tenant);
            change.setString(2, kind);
            change.executeUpdate();
        }
    }

    static Connection asApplication() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), "razao_app", "razao_app");
    }

    static Connection asOwner() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    static List<String> readTopic(String topic, String key, int expected) {
        var props = Map.<String, Object>of(
            ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
            ConsumerConfig.GROUP_ID_CONFIG, "it-" + UUID.randomUUID(),
            ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
            ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
            ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        var amounts = new ArrayList<String>();
        try (var consumer = new KafkaConsumer<String, String>(props)) {
            consumer.subscribe(List.of(topic));
            await().atMost(Duration.ofSeconds(30)).until(() -> {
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

    /** Aplica as alíquotas do pedido. Antes de 2027 elas não vêm: valem as de teste, 0,9% e 0,1%. */
    private static CalculationResponse calculate(CalculationRequest op) {
        var objects = new ArrayList<CalculationResponse.TaxedObject>();
        BigDecimal cbs = BigDecimal.ZERO, state = BigDecimal.ZERO, city = BigDecimal.ZERO;
        for (var item : op.items()) {
            var base = item.taxBase();
            var rates = item.nominalRates() != null ? item.nominalRates()
                : new CalculationRequest.NominalRates(new BigDecimal("0.90"), new BigDecimal("0.10"), new BigDecimal("0.00"));
            var vCbs = percent(base, rates.cbs());
            var vState = percent(base, rates.ibsState());
            var vCity = percent(base, rates.ibsCity());
            cbs = cbs.add(vCbs);
            state = state.add(vState);
            city = city.add(vCity);
            objects.add(new CalculationResponse.TaxedObject(item.number(), new CalculationResponse.ObjectTaxes(null,
                new CalculationResponse.IbsCbsGroup(item.taxSituation(), item.taxClassification(), new CalculationResponse.Amounts(
                    base.toPlainString(),
                    new CalculationResponse.Portion(rates.ibsState().toPlainString(), vState.toPlainString(), null, null),
                    new CalculationResponse.Portion(rates.ibsCity().toPlainString(), vCity.toPlainString(), null, null),
                    vState.add(vCity).toPlainString(),
                    new CalculationResponse.Portion(rates.cbs().toPlainString(), vCbs.toPlainString(), null, null)),
                    new CalculationResponse.Notes("teste", "teste", "teste")))));
        }
        var total = new CalculationResponse.Total(new CalculationResponse.TotalTaxes(
            new CalculationResponse.SelectiveTaxTotal("0.00"),
            new CalculationResponse.IbsCbsTotal("0",
                new CalculationResponse.IbsTotal(new CalculationResponse.TotalAmount(state.toPlainString()),
                    new CalculationResponse.TotalAmount(city.toPlainString()), state.add(city).toPlainString()),
                new CalculationResponse.TotalAmount(cbs.toPlainString()))));
        return new CalculationResponse(objects, total);
    }

    private static BigDecimal percent(BigDecimal base, BigDecimal rate) {
        return base.multiply(rate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_EVEN);
    }
}
