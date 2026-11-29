package dev.azbito.razao.e2e;

import static dev.azbito.razao.e2e.ClienteApi.cnpjAleatorio;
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

import dev.azbito.razao.e2e.ClienteApi.Resposta;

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
 * docker compose up -d --build --wait
 * ./mvnw -Pe2e verify
 * </pre>
 *
 * Os valores esperados de tributo vêm do exemplo publicado na documentação da própria
 * calculadora (docs/exemplos.md do repositório da Receita), com as mesmas alíquotas de teste
 * (CBS 8,8%, IBS 0,05% + 0,05%) que o sistema usa por padrão para 2027.
 */
class RazaoE2E {

    private static final Duration ESPERA = Duration.ofSeconds(30);
    private static final String COMPETENCIA = "2027-03";

    private static ClienteApi contadorTatui;
    private static ClienteApi auditorTatui;
    private static ClienteApi contadorCuritiba;

    @BeforeAll
    static void login() {
        contadorTatui = ClienteApi.comoUsuario("contador.tatui");
        auditorTatui = ClienteApi.comoUsuario("auditor.tatui");
        contadorCuritiba = ClienteApi.comoUsuario("contador.curitiba");
    }

    @Test
    @DisplayName("Venda e compra passam pela calculadora real e viram lançamentos, apuração e eventos no Kafka")
    void fluxoCompleto() {
        String empresa = cadastrarEmpresa(contadorTatui);

        // ---- Venda: arroz da cesta básica (redução de 100%) + curso (educação, redução de 60%)
        Resposta venda = contadorTatui.post("/api/companies/" + empresa + "/documents", """
            {"tipo":"SAIDA","modelo":"55","numero":"1001","emitidoEm":"2027-03-10T10:00:00-03:00",
             "itens":[
               {"descricao":"Arroz tipo 1","ncm":"10063021","cst":"200","cClassTrib":"200003",
                "quantidade":20,"unidade":"KG","valor":100.00},
               {"descricao":"Curso livre","nbs":"122011200","cst":"200","cClassTrib":"200028",
                "quantidade":1,"unidade":"UN","valor":1200.00}]}
            """);
        assertThat(venda.status()).as(venda.corpo().toString()).isEqualTo(201);

        JsonNode arroz = venda.json().get("itens").get(0);
        JsonNode curso = venda.json().get("itens").get(1);
        assertThat(dec(arroz, "cbs")).as("cesta básica: redução de 100%").isZero();
        // Mesmos números da documentação da Receita: R$ 1.200,00, redução de 60%.
        assertThat(dec(curso, "aliquotaCbs")).isEqualByComparingTo("3.52");
        assertThat(dec(curso, "cbs")).isEqualByComparingTo("42.24");
        assertThat(dec(curso, "ibsUf")).isEqualByComparingTo("0.24");
        assertThat(dec(curso, "ibsMunicipio")).isEqualByComparingTo("0.24");
        assertThat(curso.get("memoriaCalculo").asString()).contains("CBS:");
        assertThat(venda.json().get("calculoSimulado").asBoolean())
            .as("alíquotas de 2027 informadas pelo sistema: calculadora marca como simulado").isTrue();

        // ---- Compra: notebook, tributação integral (gera crédito)
        Resposta compra = contadorTatui.post("/api/companies/" + empresa + "/documents", """
            {"tipo":"ENTRADA","modelo":"55","numero":"55870","emitidoEm":"2027-03-12T14:30:00-03:00",
             "itens":[{"descricao":"Notebook","ncm":"84713012","cst":"000","cClassTrib":"000001",
                       "quantidade":1,"unidade":"UN","valor":3000.00}]}
            """);
        assertThat(compra.status()).as(compra.corpo().toString()).isEqualTo(201);
        assertThat(dec(compra.json(), "cbs")).isEqualByComparingTo("264.00");
        assertThat(dec(compra.json(), "ibsUf")).isEqualByComparingTo("1.50");

        // ---- Apuração (assíncrona): crédito da compra maior que o débito da venda
        await().atMost(ESPERA).untilAsserted(() -> {
            Resposta apuracao = contadorTatui.get("/api/companies/" + empresa + "/tax-periods/" + COMPETENCIA);
            assertThat(apuracao.status()).isEqualTo(200);
            JsonNode a = apuracao.json();
            assertThat(a.get("quantidadeDocumentos").asInt()).isEqualTo(2);
            assertThat(dec(a, "debitoCbs")).isEqualByComparingTo("42.24");
            assertThat(dec(a, "creditoCbs")).isEqualByComparingTo("264.00");
            assertThat(dec(a, "cbsARecolher")).isZero();
            assertThat(dec(a, "saldoCredorCbs")).isEqualByComparingTo("221.76");
        });

        // ---- Contabilidade (assíncrona): um lançamento por documento, balancete fechando
        String lancamentos = "/api/companies/" + empresa + "/journal-entries?from=2027-03-01&to=2027-03-31";
        await().atMost(ESPERA).untilAsserted(() -> assertThat(contadorTatui.get(lancamentos).json().size()).isEqualTo(2));

        JsonNode balancete = contadorTatui.get("/api/companies/" + empresa + "/trial-balance?from=2027-03-01&to=2027-03-31").json();
        assertThat(balancete.get("balanceado").asBoolean()).isTrue();
        assertThat(saldo(balancete, "1.1.4.01")).as("CBS a recuperar").isEqualByComparingTo("264.00");
        assertThat(saldo(balancete, "2.1.3.01")).as("CBS a recolher").isEqualByComparingTo("42.24");

        // ---- Fechamento: compensa o débito com o crédito (lançamento de apuração)
        Resposta fechamento = contadorTatui.post("/api/companies/" + empresa + "/tax-periods/" + COMPETENCIA + "/close");
        assertThat(fechamento.status()).as(fechamento.corpo().toString()).isEqualTo(200);
        assertThat(fechamento.json().get("status").asString()).isEqualTo("FECHADA");
        await().atMost(ESPERA).untilAsserted(() -> assertThat(contadorTatui.get(lancamentos).json().size()).isEqualTo(3));

        JsonNode depois = contadorTatui.get("/api/companies/" + empresa + "/trial-balance?from=2027-03-01&to=2027-03-31").json();
        assertThat(saldo(depois, "2.1.3.01")).as("CBS a recolher zerada pela compensação").isZero();
        assertThat(saldo(depois, "1.1.4.01")).as("crédito que sobra para abril").isEqualByComparingTo("221.76");

        // ---- Eventos externalizados para o Kafka, com a empresa como chave
        assertThat(lerTopico("razao.fiscal.documento-registrado", empresa, 2)).hasSize(2);
        assertThat(lerTopico("razao.apuracao.fechada", empresa, 1)).hasSize(1);
    }

    @Test
    @DisplayName("Erro de classificação vindo da calculadora volta como 422 com a mensagem da Receita")
    void calculadoraRejeitaNcmNaoVinculada() {
        String empresa = cadastrarEmpresa(contadorTatui);

        Resposta r = contadorTatui.post("/api/companies/" + empresa + "/documents", """
            {"tipo":"SAIDA","modelo":"55","numero":"2","emitidoEm":"2027-03-10T10:00:00-03:00",
             "itens":[{"descricao":"Carne","ncm":"02013000","cst":"200","cClassTrib":"200035",
                       "quantidade":1,"unidade":"KG","valor":80.00}]}
            """);

        assertThat(r.status()).isEqualTo(422);
        assertThat(r.json().get("code").asString()).isEqualTo("FIS-002");
        assertThat(r.json().get("detail").asString()).contains("02013000");
        assertThat(contadorTatui.get("/api/companies/" + empresa + "/documents?period=" + COMPETENCIA).json().size())
            .as("documento rejeitado não é gravado").isZero();
    }

    @Test
    @DisplayName("Mesma NF-e não entra duas vezes na mesma empresa")
    void documentoDuplicado() {
        String empresa = cadastrarEmpresa(contadorTatui);
        String chave = ClienteApi.chaveAleatoria();
        String nota = """
            {"tipo":"ENTRADA","modelo":"55","chaveAcesso":"%s","numero":"7","emitidoEm":"2027-03-05T09:00:00-03:00",
             "itens":[{"descricao":"Notebook","ncm":"84713012","cst":"000","cClassTrib":"000001",
                       "quantidade":1,"unidade":"UN","valor":100.00}]}
            """.formatted(chave);

        assertThat(contadorTatui.post("/api/companies/" + empresa + "/documents", nota).status()).isEqualTo(201);
        assertThat(contadorTatui.post("/api/companies/" + empresa + "/documents", nota).status()).isIn(409, 422);
    }

    @Test
    @DisplayName("Segurança: sem token, papel errado e outro escritório")
    void seguranca() {
        String empresa = cadastrarEmpresa(contadorTatui);

        Resposta semToken = ClienteApi.anonimo().get("/api/companies");
        assertThat(semToken.status()).as("sem token").isEqualTo(401);
        assertThat(semToken.json().get("code").asString()).isEqualTo("AUT-001");
        assertThat(auditorTatui.get("/api/companies/" + empresa).status()).as("auditor lê").isEqualTo(200);
        Resposta auditorEscrevendo = auditorTatui.post("/api/companies", novaEmpresa(cnpjAleatorio()));
        assertThat(auditorEscrevendo.status()).as("auditor não escreve").isEqualTo(403);
        assertThat(auditorEscrevendo.json().get("code").asString()).isEqualTo("AUT-002");
        Resposta outroEscritorio = contadorCuritiba.emIdioma("en").get("/api/companies/" + empresa);
        assertThat(outroEscritorio.status()).as("outro escritório não enxerga (RLS)").isEqualTo(404);
        assertThat(outroEscritorio.json().get("code").asString()).isEqualTo("EMP-001");
        assertThat(outroEscritorio.json().get("detail").asString()).isEqualTo("Company " + empresa + " not found.");
        assertThat(contadorCuritiba.get("/api/companies").json().findValues("id").stream().map(JsonNode::asString))
            .doesNotContain(empresa);
    }

    @Test
    @DisplayName("Lançamento manual desbalanceado é recusado e estorno inverte o original")
    void lancamentoManualEEstorno() {
        String empresa = cadastrarEmpresa(contadorTatui);
        String url = "/api/companies/" + empresa + "/journal-entries";

        Resposta errado = contadorTatui.post(url, """
            {"data":"2027-03-02","historico":"Integralização","partidas":[
              {"conta":"1.1.1.02","tipo":"D","valor":10000.00},
              {"conta":"2.3.1.01","tipo":"C","valor":9000.00}]}
            """);
        assertThat(errado.status()).isEqualTo(422);

        Resposta certo = contadorTatui.post(url, """
            {"data":"2027-03-02","historico":"Integralização de capital","partidas":[
              {"conta":"1.1.1.02","tipo":"D","valor":10000.00},
              {"conta":"2.3.1.01","tipo":"C","valor":10000.00}]}
            """);
        assertThat(certo.status()).as(certo.corpo().toString()).isEqualTo(201);

        String id = certo.json().get("id").asString();
        Resposta estorno = contadorTatui.post("/api/journal-entries/" + id + "/reversal",
            "{\"data\":\"2027-03-03\",\"motivo\":\"valor errado\"}");
        assertThat(estorno.status()).isEqualTo(201);
        assertThat(estorno.json().get("origem").asString()).isEqualTo("ESTORNO");

        assertThat(contadorTatui.post("/api/journal-entries/" + id + "/reversal",
            "{\"data\":\"2027-03-03\",\"motivo\":\"de novo\"}").status()).as("só um estorno por lançamento").isEqualTo(422);

        JsonNode balancete = contadorTatui.get("/api/companies/" + empresa + "/trial-balance?from=2027-03-01&to=2027-03-31").json();
        assertThat(saldo(balancete, "1.1.1.02")).as("bancos zerado após estorno").isZero();
    }

    @Test
    @DisplayName("Logo da empresa vai pro bucket (R2/MinIO) e volta por URL assinada")
    void logoDaEmpresa() throws IOException {
        String empresa = cadastrarEmpresa(contadorTatui);
        String url = "/api/companies/" + empresa + "/logo";
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB), "png", out);
        byte[] png = out.toByteArray();

        Resposta envio = contadorTatui.putArquivo(url, "file", "logo.png", "image/png", png);
        assertThat(envio.status()).as(envio.corpo().toString()).isEqualTo(200);
        String urlAssinada = envio.json().get("url").asString();
        assertThat(ClienteApi.baixar(urlAssinada).body()).as("download direto do bucket").isEqualTo(png);

        assertThat(auditorTatui.get(url).status()).as("auditor vê o logo").isEqualTo(200);
        assertThat(auditorTatui.putArquivo(url, "file", "logo.png", "image/png", png).status())
            .as("auditor não troca o logo").isEqualTo(403);
        assertThat(contadorCuritiba.get(url).status()).as("outro escritório").isEqualTo(404);
        assertThat(contadorTatui.putArquivo(url, "file", "logo.png", "image/png", "<svg/>".getBytes()).status())
            .as("conteúdo que não é imagem").isEqualTo(422);

        assertThat(contadorTatui.delete(url).status()).isEqualTo(204);
        assertThat(contadorTatui.get(url).status()).isEqualTo(404);
        assertThat(ClienteApi.baixar(urlAssinada).statusCode()).as("objeto apagado do bucket").isEqualTo(404);
    }

    @Test
    @DisplayName("Emissão de NF-e: perfil do escritório, calculadora real, XML assinado e válido no XSD, lançamento contábil")
    void emissaoDeNfe() {
        String empresa = cadastrarEmpresa(contadorTatui);
        String sufixo = UUID.randomUUID().toString().substring(0, 8);

        Resposta perfil = contadorTatui.post("/api/invoice-profiles", """
            {"nome":"Venda Lucro Presumido %s","naturezaOperacao":"Venda de mercadoria",
             "cfopInterno":"5102","cfopInterestadual":"6102",
             "icms":{"cst":"00","aliquotaInterna":18,"aliquotaInterestadual":12},
             "pis":{"cst":"01","aliquota":0.65},"cofins":{"cst":"01","aliquota":3.00},
             "informacoesComplementares":"Teste E2E"}
            """.formatted(sufixo));
        assertThat(perfil.status()).as(perfil.corpo().toString()).isEqualTo(201);

        Resposta config = contadorTatui.put("/api/companies/" + empresa + "/invoice-settings", """
            {"perfilPadraoId":"%s","inscricaoEstadual":"123456789012","serie":1,
             "endereco":{"logradouro":"Rua XV de Novembro","numero":"100","bairro":"Centro","municipio":"Tatuí","cep":"18270000"}}
            """.formatted(perfil.json().get("id").asString()));
        assertThat(config.status()).as(config.corpo().toString()).isEqualTo(200);

        // O contador só informa destinatário e itens.
        Resposta nota = contadorTatui.post("/api/companies/" + empresa + "/invoices", """
            {"destinatario":{"documento":"11.444.777/0001-61","nome":"Atacado Curitiba LTDA",
               "endereco":{"logradouro":"Av. Sete de Setembro","numero":"200","bairro":"Centro",
                           "municipioIbge":4106902,"municipio":"Curitiba","uf":"PR","cep":"80010000"}},
             "itens":[{"codigo":"ARZ-01","descricao":"Arroz tipo 1 5kg","ncm":"10063021","quantidade":2,"valorUnitario":600}]}
            """);
        assertThat(nota.status()).as(nota.corpo().toString()).isEqualTo(201);
        assertThat(nota.json().get("status").asString()).isEqualTo("AUTORIZADA");
        assertThat(nota.json().get("numero").asInt()).isEqualTo(1);
        assertThat(dec(nota.json(), "valorTotal")).isEqualByComparingTo("1200.00");

        String xml = contadorTatui.getTexto("/api/invoices/" + nota.json().get("id").asString() + "/xml");
        assertThat(xml).contains("<cStat>100</cStat>", "<CFOP>6102</CFOP>", "<pICMS>12.00</pICMS>",
            "<vCBS>" + dec(nota.json(), "cbs").setScale(2) + "</vCBS>", "<infCpl>Teste E2E</infCpl>");
        assertThat(new dev.azbito.razao.emissao.internal.nfe.ValidadorSchema().validarNfeProc(xml)).isEmpty();

        // A nota emitida entra no fiscal como saída e vira lançamento.
        Resposta documento = contadorTatui.get("/api/documents/" + nota.json().get("documentoFiscalId").asString());
        assertThat(documento.json().get("tipo").asString()).isEqualTo("SAIDA");
        String competencia = nota.json().get("competencia").asString();
        var mes = java.time.YearMonth.parse(competencia);
        await().atMost(ESPERA).untilAsserted(() -> assertThat(contadorTatui.get("/api/companies/" + empresa
                + "/journal-entries?from=" + mes.atDay(1) + "&to=" + mes.atEndOfMonth()).json().size())
            .isEqualTo(1));

        // Auditor consulta, mas não emite.
        assertThat(auditorTatui.get("/api/companies/" + empresa + "/invoices?period=" + competencia).json().size())
            .isEqualTo(1);
        assertThat(auditorTatui.post("/api/companies/" + empresa + "/invoices", "{}").status()).isEqualTo(403);
    }

    // ------------------------------------------------------------------ helpers

    private static String cadastrarEmpresa(ClienteApi cliente) {
        Resposta r = cliente.post("/api/companies", novaEmpresa(cnpjAleatorio()));
        assertThat(r.status()).as(r.corpo().toString()).isEqualTo(201);
        return r.json().get("id").asString();
    }

    private static String novaEmpresa(String cnpj) {
        return """
            {"cnpj":"%s","razaoSocial":"Empresa E2E %s","uf":"SP","municipioIbge":3554003,"regime":"REGULAR"}
            """.formatted(cnpj, UUID.randomUUID().toString().substring(0, 8));
    }

    private static BigDecimal dec(JsonNode node, String campo) {
        return node.get(campo).decimalValue();
    }

    private static BigDecimal saldo(JsonNode balancete, String conta) {
        for (JsonNode linha : balancete.get("contas")) {
            if (conta.equals(linha.get("conta").asString())) {
                return linha.get("saldoFinal").decimalValue();
            }
        }
        return BigDecimal.ZERO;
    }

    private static List<String> lerTopico(String topico, String chave, int esperado) {
        var props = Map.<String, Object>of(
            ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, ClienteApi.KAFKA,
            ConsumerConfig.GROUP_ID_CONFIG, "e2e-" + UUID.randomUUID(),
            ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
            ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
            ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        var valores = new ArrayList<String>();
        try (var consumer = new KafkaConsumer<String, String>(props)) {
            consumer.subscribe(List.of(topico));
            await().atMost(ESPERA).until(() -> {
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
}
