package dev.azbito.razao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import dev.azbito.razao.emissao.internal.nfe.ValidadorSchema;
import dev.azbito.razao.fiscal.internal.calculadora.CalculadoraTributosApi;
import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.fiscal.internal.calculadora.OperacaoCalculo;
import dev.azbito.razao.fiscal.internal.calculadora.RespostaCalculo;
import dev.azbito.razao.plataforma.mensageria.Topicos;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Fluxo completo com PostgreSQL e Kafka reais (Testcontainers). Só a calculadora da Receita é
 * simulada, com as mesmas alíquotas de teste dos exemplos dela (CBS 8,8%, IBS 0,05% + 0,05%).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class FluxoContabilIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine")
        .withInitScript("db/init-roles.sql");

    @Container
    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.0");

    /** Faz o papel do Cloudflare R2 (mesma API S3). */
    @Container
    static final MinIOContainer MINIO = new MinIOContainer("minio/minio:RELEASE.2025-04-22T22-12-26Z");

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry r) {
        // Aplicação como razao_app (sujeito a RLS); Flyway como dono do schema.
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", () -> "razao_app");
        r.add("spring.datasource.password", () -> "razao_app");
        r.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        r.add("spring.flyway.user", POSTGRES::getUsername);
        r.add("spring.flyway.password", POSTGRES::getPassword);
        r.add("razao.eventos.reenvio.habilitado", () -> "false");
        r.add("razao.armazenamento.endpoint", MINIO::getS3URL);
        r.add("razao.armazenamento.access-key", MINIO::getUserName);
        r.add("razao.armazenamento.secret-key", MINIO::getPassword);
        r.add("razao.armazenamento.criar-bucket", () -> "true");
    }

    @Autowired
    MockMvc mvc;

    @MockitoBean
    CalculadoraTributosApi calculadora;

    @MockitoBean
    JwtDecoder jwtDecoder;

    private final JsonMapper json = JsonMapper.builder().build();

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ComId(UUID id) {
    }

    @BeforeEach
    void calculadoraSimulada() {
        given(calculadora.calcularRegimeGeral(any())).willAnswer(inv -> ResponseEntity.ok()
            .header("x-warning-dados-simulados", "1")
            .body(calcular(inv.getArgument(0))));
    }

    @Test
    void vendaECompraGeramLancamentosApuracaoEEventoNoKafka() throws Exception {
        var escritorio = UUID.randomUUID();
        UUID empresa = cadastrarEmpresa(escritorio, "11222333000181");

        JsonNode venda = registrar(escritorio, empresa, "SAIDA", "1", "1000.00");
        assertThat(venda.get("cbs").decimalValue()).isEqualByComparingTo("88.00");
        assertThat(venda.get("valorTotal").decimalValue()).isEqualByComparingTo("1089.00");
        assertThat(venda.get("calculoSimulado").asBoolean()).isTrue();
        registrar(escritorio, empresa, "ENTRADA", "2", "500.00");

        // Listeners assíncronos: apuração e contabilidade convergem.
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            JsonNode apuracao = getJson(escritorio, "/api/companies/" + empresa + "/tax-periods/2027-03");
            assertThat(apuracao.get("quantidadeDocumentos").asInt()).isEqualTo(2);
            assertThat(apuracao.get("cbsARecolher").decimalValue()).isEqualByComparingTo("44.00");
            assertThat(apuracao.get("ibsARecolher").decimalValue()).isEqualByComparingTo("0.50");
        });
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(
            getJson(escritorio, "/api/companies/" + empresa + "/journal-entries?from=2027-03-01&to=2027-03-31").size())
            .isEqualTo(2));

        JsonNode balancete = getJson(escritorio, "/api/companies/" + empresa + "/trial-balance?from=2027-03-01&to=2027-03-31");
        assertThat(balancete.get("balanceado").asBoolean()).isTrue();

        // Fechamento compensa débito com crédito via evento.
        mvc.perform(como(escritorio, post("/api/companies/" + empresa + "/tax-periods/2027-03/close")))
            .andExpect(status().isOk());
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(
            getJson(escritorio, "/api/companies/" + empresa + "/journal-entries?from=2027-03-01&to=2027-03-31").size())
            .isEqualTo(3));

        // Eventos externalizados para o Kafka com a empresa como chave.
        assertThat(lerTopico(Topicos.DOCUMENTO_FISCAL_REGISTRADO, empresa.toString(), 2)).hasSize(2);
    }

    @Test
    void notaNoFimDoMesFicaNaCompetenciaDoFusoDaEmissao() throws Exception {
        var escritorio = UUID.randomUUID();
        UUID empresa = cadastrarEmpresa(escritorio, "11222333000181");

        // 31/03 às 22h em Brasília já é 01/04 em UTC.
        JsonNode nota = registrar(escritorio, empresa, "SAIDA", "99", "10.00", "2027-03-31T22:00:00-03:00");

        assertThat(json.readValue(json.writeValueAsString(nota.get("competencia")), String.class)).isEqualTo("2027-03");
    }

    @Test
    void logoVaiProBucketEVoltaPorUrlAssinada() throws Exception {
        var escritorio = UUID.randomUUID();
        UUID empresa = cadastrarEmpresa(escritorio, "11222333000181");
        String url = "/api/companies/" + empresa + "/logo";
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB), "png", out);
        byte[] png = out.toByteArray();

        JsonNode logo = json.readTree(mvc.perform(multipart(HttpMethod.PUT, url)
                .file(new MockMultipartFile("file", "logo.png", "image/png", png))
                .with(contador(escritorio)))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString());
        assertThat(logo.get("contentType").asString()).isEqualTo("image/png");
        assertThat(logo.get("expiraEm")).as("URL assinada tem validade").isNotNull();

        // A URL assinada baixa o mesmo arquivo direto do bucket, sem passar pela API.
        String urlAssinada = logo.get("url").asString();
        assertThat(baixar(urlAssinada).body()).isEqualTo(png);
        assertThat(getJson(escritorio, "/api/companies/" + empresa).get("possuiLogo").asBoolean()).isTrue();

        // Extensão .png não engana: o conteúdo é verificado pelos bytes.
        mvc.perform(multipart(HttpMethod.PUT, url)
                .file(new MockMultipartFile("file", "logo.png", "image/png", "<svg onload=alert(1)>".getBytes()))
                .with(contador(escritorio)))
            .andExpect(status().is(422));

        mvc.perform(como(UUID.randomUUID(), get(url))).andExpect(status().isNotFound());

        mvc.perform(como(escritorio, delete(url))).andExpect(status().isNoContent());
        mvc.perform(como(escritorio, get(url))).andExpect(status().isNotFound());
        assertThat(baixar(urlAssinada).statusCode()).as("objeto apagado do bucket").isEqualTo(404);
    }

    private static HttpResponse<byte[]> baixar(String url) throws Exception {
        try (var http = HttpClient.newHttpClient()) {
            return http.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofByteArray());
        }
    }

    @Test
    void escritorioNaoEnxergaDadosDeOutroEscritorio() throws Exception {
        var escritorioA = UUID.randomUUID();
        var escritorioB = UUID.randomUUID();
        UUID empresaA = cadastrarEmpresa(escritorioA, "12ABC34501DE35");

        mvc.perform(como(escritorioB, get("/api/companies/" + empresaA))).andExpect(status().isNotFound());
        assertThat(getJson(escritorioB, "/api/companies").size()).isZero();
        assertThat(getJson(escritorioA, "/api/companies").size()).isEqualTo(1);
    }

    @Test
    void lancamentoDesbalanceadoEhRejeitado() throws Exception {
        var escritorio = UUID.randomUUID();
        UUID empresa = cadastrarEmpresa(escritorio, "11444777000161");

        mvc.perform(como(escritorio, post("/api/companies/" + empresa + "/journal-entries")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"data":"2027-03-05","historico":"Erro","partidas":[
                      {"conta":"1.1.1.01","tipo":"D","valor":100.00},
                      {"conta":"2.3.1.01","tipo":"C","valor":90.00}]}
                    """)))
            .andExpect(status().is(422));
    }

    @Test
    void errosTemCodigoEMensagemNoIdiomaDoCliente() throws Exception {
        var escritorio = UUID.randomUUID();
        UUID empresa = cadastrarEmpresa(escritorio, "11444777000161");
        String desbalanceado = """
            {"data":"2027-03-05","historico":"Erro","partidas":[
              {"conta":"1.1.1.01","tipo":"D","valor":100.00},
              {"conta":"2.3.1.01","tipo":"C","valor":90.00}]}
            """;

        for (String[] caso : List.of(
                new String[] {"en-US,en;q=0.9", "Entries do not balance"},
                new String[] {"es", "Las partidas no cuadran"},
                new String[] {"pt-BR", "As partidas não fecham"})) {
            JsonNode erro = erro(mvc.perform(como(escritorio, post("/api/companies/" + empresa + "/journal-entries")
                    .header("Accept-Language", caso[0])
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(desbalanceado)))
                .andExpect(status().is(422)));
            assertThat(erro.get("code").asString()).isEqualTo("CTB-002");
            assertThat(erro.get("type").asString()).endsWith("/CTB-002");
            assertThat(erro.get("detail").asString()).startsWith(caso[1]).contains("100.00", "90.00");
        }

        // Bean Validation: código GER-001 e cada campo com a mensagem no idioma pedido.
        JsonNode invalido = erro(mvc.perform(como(escritorio, post("/api/companies")
                .header("Accept-Language", "en")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")))
            .andExpect(status().isBadRequest()));
        assertThat(invalido.get("code").asString()).isEqualTo("GER-001");
        assertThat(invalido.get("errors").findValues("field").stream().map(JsonNode::asString))
            .contains("cnpj", "razaoSocial", "regime");

        // Erro do filtro de segurança também sai com código e traduzido.
        JsonNode semToken = erro(mvc.perform(get("/api/companies").header("Accept-Language", "es"))
            .andExpect(status().isUnauthorized()));
        assertThat(semToken.get("code").asString()).isEqualTo("AUT-001");
        assertThat(semToken.get("detail").asString()).startsWith("Se requiere autenticación");

        // Catálogo público com todos os códigos.
        JsonNode catalogo = erro(mvc.perform(get("/api/error-codes").header("Accept-Language", "en"))
            .andExpect(status().isOk()));
        assertThat(catalogo.size()).isEqualTo(CodigoErro.values().length);
    }

    private JsonNode erro(org.springframework.test.web.servlet.ResultActions resultado) throws Exception {
        return json.readTree(resultado.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    void bancoBloqueiaAcessoSemTenantEAlteracaoDeLancamento() throws Exception {
        try (var conexao = DriverManager.getConnection(POSTGRES.getJdbcUrl(), "razao_app", "razao_app");
             var stmt = conexao.createStatement()) {
            // Sem app.escritorio_id: RLS não devolve nenhuma linha.
            try (var rs = stmt.executeQuery("select count(*) from empresa")) {
                rs.next();
                assertThat(rs.getInt(1)).isZero();
            }
            // Escrituração imutável: razao_app não tem UPDATE nem DELETE em lancamento.
            assertThatThrownBy(() -> stmt.executeUpdate("update lancamento set historico = 'adulterado'"))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("permission denied");
        }
    }

    @Test
    void emiteNfeComPerfilDoEscritorioERegistraComoSaida() throws Exception {
        var escritorio = UUID.randomUUID();
        UUID empresa = cadastrarEmpresa(escritorio, "11222333000181");
        String notas = "/api/companies/" + empresa + "/invoices";

        // Perfil configurado uma vez no escritório.
        mvc.perform(como(escritorio, post("/api/invoice-profiles").contentType(MediaType.APPLICATION_JSON).content("""
                {"nome":"Venda - Lucro Presumido SP","padraoDoEscritorio":true,"naturezaOperacao":"Venda de mercadoria",
                 "cfopInterno":"5102","cfopInterestadual":"6102",
                 "icms":{"cst":"00","aliquotaInterna":18,"aliquotaInterestadual":12},
                 "pis":{"cst":"01","aliquota":0.65},"cofins":{"cst":"01","aliquota":3.00}}
                """)))
            .andExpect(status().isCreated());

        // Sem configuração da empresa ainda.
        assertThat(erro(mvc.perform(como(escritorio, post(notas).contentType(MediaType.APPLICATION_JSON)
                .content(pedidoNota("11444777000161"))))
            .andExpect(status().is(422))).get("code").asString()).isEqualTo("EMI-002");

        configurarEmissao(escritorio, empresa, "HOMOLOGACAO");

        // Prévia mostra o perfil aplicado sem consumir número.
        JsonNode previa = json.readTree(mvc.perform(como(escritorio, post(notas + "/preview")
                .contentType(MediaType.APPLICATION_JSON).content(pedidoNota("11444777000161"))))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(previa.get("itens").get(0).get("cfop").asString()).isEqualTo("6102");
        assertThat(previa.get("numero").asInt()).isEqualTo(1);

        // SEFAZ simulada recusa produção (252): 422, rollback e o número 1 continua livre.
        configurarEmissao(escritorio, empresa, "PRODUCAO");
        JsonNode rejeicao = erro(mvc.perform(como(escritorio, post(notas).contentType(MediaType.APPLICATION_JSON)
                .content(pedidoNota("11444777000161"))))
            .andExpect(status().is(422)));
        assertThat(rejeicao.get("code").asString()).isEqualTo("EMI-004");
        assertThat(rejeicao.get("details").get(0).get("status").asString()).isEqualTo("252");
        configurarEmissao(escritorio, empresa, "HOMOLOGACAO");

        assertThat(erro(mvc.perform(como(escritorio, post(notas).contentType(MediaType.APPLICATION_JSON)
                .content(pedidoNota("11444777000162"))))
            .andExpect(status().is(422))).get("code").asString()).isEqualTo("EMI-006");

        JsonNode nota = json.readTree(mvc.perform(como(escritorio, post(notas).contentType(MediaType.APPLICATION_JSON)
                .content(pedidoNota("11444777000161"))))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        assertThat(nota.get("numero").asInt()).isEqualTo(1);
        assertThat(nota.get("status").asString()).isEqualTo("AUTORIZADA");
        assertThat(nota.get("chaveAcesso").asString()).hasSize(44).startsWith("35");
        assertThat(nota.get("protocolo").asString()).hasSize(15);
        assertThat(nota.get("cbs").decimalValue()).isEqualByComparingTo("105.60");

        // XML autorizado: NF-e assinada + protocolo, válido no XSD oficial.
        String xml = mvc.perform(como(escritorio, get("/api/invoices/" + nota.get("id").asString() + "/xml")))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(xml).contains("<cStat>100</cStat>", "<CFOP>6102</CFOP>", "<pICMS>12.00</pICMS>", "<pPIS>0.65</pPIS>");
        assertThat(new ValidadorSchema().validarNfeProc(xml)).isEmpty();

        // Virou documento de saída no fiscal e, pelo outbox, lançamento contábil.
        JsonNode documento = getJson(escritorio, "/api/documents/" + nota.get("documentoFiscalId").asString());
        assertThat(documento.get("tipo").asString()).isEqualTo("SAIDA");
        assertThat(documento.get("chaveAcesso").asString()).isEqualTo(nota.get("chaveAcesso").asString());
        var mes = java.time.YearMonth.from(OffsetDateTime.parse(nota.get("emitidaEm").asString()));
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(getJson(escritorio,
                "/api/companies/" + empresa + "/journal-entries?from=" + mes.atDay(1) + "&to=" + mes.atEndOfMonth()).size())
            .isEqualTo(1));

        // Numeração: não volta para número usado.
        mvc.perform(como(escritorio, put("/api/companies/" + empresa + "/invoice-settings")
                .contentType(MediaType.APPLICATION_JSON).content(configuracao("HOMOLOGACAO", ",\"proximoNumero\":1"))))
            .andExpect(status().is(422));
        assertThat(getJson(escritorio, "/api/companies/" + empresa + "/invoice-settings").get("proximoNumero").asInt())
            .isEqualTo(2);
    }

    private void configurarEmissao(UUID escritorio, UUID empresa, String ambiente) throws Exception {
        mvc.perform(como(escritorio, put("/api/companies/" + empresa + "/invoice-settings")
                .contentType(MediaType.APPLICATION_JSON).content(configuracao(ambiente, ""))))
            .andExpect(status().isOk());
    }

    private static String configuracao(String ambiente, String extra) {
        return """
            {"inscricaoEstadual":"123456789012","serie":1,"ambiente":"%s",
             "endereco":{"logradouro":"Rua XV de Novembro","numero":"100","bairro":"Centro","municipio":"Tatuí","cep":"18270000"}%s}
            """.formatted(ambiente, extra);
    }

    /** Só o que muda de nota para nota: destinatário (em Curitiba, venda interestadual) e itens. */
    private static String pedidoNota(String cnpjDestinatario) {
        return """
            {"destinatario":{"documento":"%s","nome":"Atacado Curitiba LTDA",
               "endereco":{"logradouro":"Av. Sete de Setembro","numero":"200","bairro":"Centro",
                           "municipioIbge":4106902,"municipio":"Curitiba","uf":"PR","cep":"80010000"}},
             "itens":[{"codigo":"ARZ-01","descricao":"Arroz tipo 1 5kg","ncm":"10063021","quantidade":2,"valorUnitario":600}]}
            """.formatted(cnpjDestinatario);
    }

    // ------------------------------------------------------------------ helpers

    private RequestPostProcessor contador(UUID escritorio) {
        return jwt().jwt(j -> j.claim("escritorio_id", escritorio.toString()))
            .authorities(new SimpleGrantedAuthority("ROLE_CONTADOR"));
    }

    private MockHttpServletRequestBuilder como(UUID escritorio, MockHttpServletRequestBuilder req) {
        return req.with(contador(escritorio));
    }

    private UUID cadastrarEmpresa(UUID escritorio, String cnpj) throws Exception {
        var resposta = mvc.perform(como(escritorio, post("/api/companies")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"cnpj":"%s","razaoSocial":"Mercadinho Tatuí","uf":"SP","municipioIbge":3554003,"regime":"REGULAR"}
                    """.formatted(cnpj))))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        return json.readValue(resposta, ComId.class).id();
    }

    private JsonNode registrar(UUID escritorio, UUID empresa, String tipo, String numero, String valor) throws Exception {
        return registrar(escritorio, empresa, tipo, numero, valor, "2027-03-10T10:00:00-03:00");
    }

    private JsonNode registrar(UUID escritorio, UUID empresa, String tipo, String numero, String valor, String emitidoEm)
            throws Exception {
        var resposta = mvc.perform(como(escritorio, post("/api/companies/" + empresa + "/documents")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"tipo":"%s","modelo":"55","numero":"%s","emitidoEm":"%s",
                     "itens":[{"descricao":"Arroz tipo 1","ncm":"10063021","cst":"000","cClassTrib":"000001",
                               "quantidade":10,"unidade":"KG","valor":%s}]}
                    """.formatted(tipo, numero, emitidoEm, valor))))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        return json.readTree(resposta);
    }

    private JsonNode getJson(UUID escritorio, String url) throws Exception {
        var resposta = mvc.perform(como(escritorio, get(url)))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return json.readTree(resposta);
    }

    private static List<String> lerTopico(String topico, String chave, int esperado) {
        var props = Map.<String, Object>of(
            ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
            ConsumerConfig.GROUP_ID_CONFIG, "it-" + UUID.randomUUID(),
            ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
            ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
            ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        var valores = new ArrayList<String>();
        try (var consumer = new KafkaConsumer<String, String>(props)) {
            consumer.subscribe(List.of(topico));
            await().atMost(Duration.ofSeconds(30)).until(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(r -> {
                    if (chave.equals(r.key())) {
                        valores.add(r.value());
                    }
                });
                return valores.size() >= esperado;
            });
        }
        return valores;
    }

    /** Calculadora fake: CBS 8,8%, IBS UF 0,05%, IBS município 0,05%, sem redução. */
    private static RespostaCalculo calcular(OperacaoCalculo op) {
        var objetos = new ArrayList<RespostaCalculo.Objeto>();
        BigDecimal cbs = BigDecimal.ZERO, uf = BigDecimal.ZERO, mun = BigDecimal.ZERO;
        for (var item : op.itens()) {
            var base = item.baseCalculo();
            var vCbs = pct(base, "8.80");
            var vUf = pct(base, "0.05");
            var vMun = pct(base, "0.05");
            cbs = cbs.add(vCbs);
            uf = uf.add(vUf);
            mun = mun.add(vMun);
            objetos.add(new RespostaCalculo.Objeto(item.numero(), new RespostaCalculo.TribCalc(null,
                new RespostaCalculo.GrupoIbsCbs(item.cst(), item.cClassTrib(), new RespostaCalculo.Valores(
                    base.toPlainString(),
                    new RespostaCalculo.Parcela("0.05", vUf.toPlainString(), null, "teste"),
                    new RespostaCalculo.Parcela("0.05", vMun.toPlainString(), null, "teste"),
                    vUf.add(vMun).toPlainString(),
                    new RespostaCalculo.Parcela("8.80", vCbs.toPlainString(), null, "teste"))))));
        }
        var total = new RespostaCalculo.Total(new RespostaCalculo.TribCalcTotal(
            new RespostaCalculo.IsTotal("0.00"),
            new RespostaCalculo.IbsCbsTotal("0",
                new RespostaCalculo.IbsTotal(new RespostaCalculo.ValorTotal(uf.toPlainString()),
                    new RespostaCalculo.ValorTotal(mun.toPlainString()), uf.add(mun).toPlainString()),
                new RespostaCalculo.ValorTotal(cbs.toPlainString()))));
        return new RespostaCalculo(objetos, total);
    }

    private static BigDecimal pct(BigDecimal base, String aliquota) {
        return base.multiply(new BigDecimal(aliquota)).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_EVEN);
    }
}
