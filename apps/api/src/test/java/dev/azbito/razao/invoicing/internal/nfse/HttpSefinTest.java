package dev.azbito.razao.invoicing.internal.nfse;

import static dev.azbito.razao.invoicing.internal.nfse.Declarations.CALLER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.sun.net.httpserver.HttpServer;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.invoicing.internal.nfe.SefazTls;
import dev.azbito.razao.invoicing.internal.nfse.ServiceInvoiceGateway.Reply;
import dev.azbito.razao.invoicing.internal.nfse.ServiceInvoiceGateway.SefinUnavailableException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

/** O cliente contra um servidor que responde no formato do Swagger da SEFIN Nacional. */
class HttpSefinTest {

    private static final String KEY = "35540032211222333000181000000000004227040000112345";

    private record Answer(int status, String body) {
    }

    private final Map<String, Answer> answers = new LinkedHashMap<>();
    private final List<String> requests = new ArrayList<>();
    private HttpServer server;
    private HttpSefin sefin;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String request = exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath();
            requests.add(request + " " + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            Answer answer = answers.getOrDefault(request, new Answer(404, ""));
            byte[] body = answer.body().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(answer.status(), body.length == 0 ? -1 : body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        URI base = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/SefinNacional/");
        sefin = new HttpSefin(Map.of(Environment.TEST, base, Environment.PRODUCTION, URI.create("http://127.0.0.1:1/")),
            new SefazTls(List.of()), Duration.ofSeconds(2), Duration.ofSeconds(5));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void sendsTheDeclarationCompressedAndReadsTheInvoice() {
        answers.put("POST /SefinNacional/nfse", new Answer(201,
            "{\"tipoAmbiente\":2,\"chaveAcesso\":\"%s\",\"nfseXmlGZipB64\":\"%s\"}".formatted(KEY, HttpSefin.pack("<NFSe>é</NFSe>"))));
        assertThat(sefin.issue(CALLER, "<DPS>ação</DPS>")).isEqualTo(new Reply.Accepted("<NFSe>é</NFSe>"));
        var body = JsonMapper.shared().readTree(requests.getFirst().replaceFirst("^\\S+ \\S+ ", ""));
        assertThat(HttpSefin.unpack(body.get("dpsXmlGZipB64").asString())).isEqualTo("<DPS>ação</DPS>");
    }

    /** A produção manda "Codigo" e "Descricao"; a documentação, tudo em minúsculas. */
    @Test
    void readsEveryReasonOfARefusal() {
        answers.put("POST /SefinNacional/nfse", new Answer(400, """
            {"erros":[{"Codigo":"E0312","Descricao":"Serviço não administrado pelo município","Complemento":"010101"},
                      {"codigo":"E0160","descricao":"Opção do Simples diverge do cadastro"}]}"""));
        assertThat(sefin.issue(CALLER, "<DPS/>")).isEqualTo(new Reply.Refused("E0312",
            "Serviço não administrado pelo município. 010101 / Opção do Simples diverge do cadastro"));
    }

    @Test
    void asksForTheInvoiceWhenTheDeclarationWasAlreadyReceived() {
        answers.put("POST /SefinNacional/nfse", new Answer(400, "{\"erros\":[{\"codigo\":\"E0014\",\"descricao\":\"Já existe\"}]}"));
        assertThat(sefin.issue(CALLER, "<DPS/>")).isInstanceOf(Reply.AlreadyReceived.class);

        assertThat(sefin.find(CALLER, "DPS1")).as("404 na consulta").isEmpty();
        answers.put("GET /SefinNacional/dps/DPS1", new Answer(200, "{\"chaveAcesso\":\"" + KEY + "\"}"));
        answers.put("GET /SefinNacional/nfse/" + KEY, new Answer(200, "{\"nfseXmlGZipB64\":\"" + HttpSefin.pack("<NFSe/>") + "\"}"));
        assertThat(sefin.find(CALLER, "DPS1")).contains("<NFSe/>");
    }

    /** A declaração existe e a nota não aparece: não é "não tem nota", é "não se sabe". */
    @Test
    void aDeclarationWithoutTheInvoiceIsNotAnAnswer() {
        answers.put("GET /SefinNacional/dps/DPS1", new Answer(200, "{\"chaveAcesso\":\"" + KEY + "\"}"));
        assertThatThrownBy(() -> sefin.find(CALLER, "DPS1")).isInstanceOf(SefinUnavailableException.class);
    }

    @Test
    void cancels() {
        String events = "/SefinNacional/nfse/" + KEY + "/eventos";
        answers.put("POST " + events, new Answer(201, "{\"eventoXmlGZipB64\":\"" + HttpSefin.pack("<evento/>") + "\"}"));
        assertThat(sefin.cancel(CALLER, KEY, "<pedRegEvento/>")).isEqualTo(new Reply.Accepted("<evento/>"));
        assertThat(requests.getFirst()).contains("pedidoRegistroEventoXmlGZipB64");

        answers.put("POST " + events, new Answer(400, "{\"erro\":{\"codigo\":\"E0822\",\"descricao\":\"Prazo expirou\"}}"));
        assertThat(sefin.cancel(CALLER, KEY, "<pedRegEvento/>")).isEqualTo(new Reply.Refused("E0822", "Prazo expirou"));

        assertThat(sefin.findCancellation(CALLER, KEY)).isEmpty();
        answers.put("GET " + events + "/101101/1", new Answer(200, "{\"eventoXmlGZipB64\":\"" + HttpSefin.pack("<evento/>") + "\"}"));
        assertThat(sefin.findCancellation(CALLER, KEY)).contains("<evento/>");
    }

    /** Nada disto diz se a nota foi gerada: ela fica aguardando e o Razão pergunta depois. */
    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403, 404, 429, 500, 503})
    void anythingElseIsNoAnswer(int status) {
        answers.put("POST /SefinNacional/nfse", new Answer(status, "<html>erro</html>"));
        assertThatThrownBy(() -> sefin.issue(CALLER, "<DPS/>")).isInstanceOf(SefinUnavailableException.class);
    }

    @Test
    void aBrokenSuccessIsNoAnswer() {
        for (String body : List.of("", "{}", "não é json", "{\"nfseXmlGZipB64\":\"@@@\"}")) {
            answers.put("POST /SefinNacional/nfse", new Answer(201, body));
            assertThatThrownBy(() -> sefin.issue(CALLER, "<DPS/>")).as(body).isInstanceOf(SefinUnavailableException.class);
        }
        var production = new ServiceInvoiceGateway.Caller(Environment.PRODUCTION, CALLER.certificate(), "x");
        assertThatThrownBy(() -> sefin.issue(production, "<DPS/>")).as("ninguém atende").isInstanceOf(SefinUnavailableException.class);
    }
}
