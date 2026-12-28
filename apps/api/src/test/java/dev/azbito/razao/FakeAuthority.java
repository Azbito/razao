package dev.azbito.razao;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Receita Federal de mentira, por HTTP e no formato do guia oficial. Confere o que a de verdade confere:
 * credencial, token em cada chamada e nenhum token no endereço de download, que é de outro servidor.
 */
final class FakeAuthority {

    static final String CLIENT_SECRET = "segredo-certo";

    record Call(String method, String path, String authorization, String body) {
    }

    private record Answer(int status, String body) {
    }

    private final HttpServer server;
    private final List<Call> calls = new ArrayList<>();
    private final Set<String> validTokens = new HashSet<>();
    private final Map<String, String> orders = new HashMap<>();
    private final Map<String, String> files = new HashMap<>();
    private final Queue<Answer> opening = new ArrayDeque<>();
    private final Queue<Answer> situations = new ArrayDeque<>();
    private int tokens;
    private int tickets;
    private boolean down;

    FakeAuthority() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", this::handle);
        server.start();
    }

    String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    synchronized void reset() {
        calls.clear();
        validTokens.clear();
        orders.clear();
        files.clear();
        opening.clear();
        situations.clear();
        tokens = 0;
        down = false;
    }

    /** Arquivo que sai para este tipo de pedido ({@code creditos}, {@code debitos} ou {@code pcont}). */
    synchronized void file(String kind, String json) {
        files.put(kind, json);
    }

    synchronized void nextOpening(int status, String body) {
        opening.add(new Answer(status, body));
    }

    synchronized void nextSituation(String body) {
        situations.add(new Answer(200, body));
    }

    synchronized void revokeTokens() {
        validTokens.clear();
    }

    synchronized void down(boolean down) {
        this.down = down;
    }

    synchronized List<Call> calls(String pathPrefix) {
        return calls.stream().filter(c -> c.path().startsWith(pathPrefix)).toList();
    }

    private void handle(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String path = exchange.getRequestURI().getPath();
        String authorization = exchange.getRequestHeaders().getFirst("Authorization");
        Answer answer = answer(new Call(exchange.getRequestMethod(), path, authorization, body));
        byte[] bytes = answer.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(answer.status(), bytes.length == 0 ? -1 : bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private synchronized Answer answer(Call call) {
        calls.add(call);
        if (down) {
            return new Answer(503, "");
        }
        String[] path = call.path().substring(1).split("/");
        if ("token".equals(path[0])) {
            return token(call);
        }
        if ("file".equals(path[0])) {
            return call.authorization() == null ? new Answer(200, files.get(orders.get(path[1]))) : new Answer(403, "");
        }
        if (call.authorization() == null || !validTokens.contains(call.authorization())) {
            return new Answer(401, "{\"codigoErro\":\"NAO_AUTORIZADO\",\"mensagemErro\":\"Token ausente, inválido ou expirado.\"}");
        }
        return switch (path[1]) {
            case "situacao" -> situations.isEmpty() ? new Answer(200, "{\"situacao\":\"CONCLUIDA\"}") : situations.poll();
            case "download" -> new Answer(200, "{\"urlAssinada\":\"%s/file/%s?assinatura=a%%2Fb\",\"urlAssinadaExpiraEm\":\"2027-04-15T13:00:00Z\"}"
                .formatted(url(), path[2]));
            default -> open(path[1]);
        };
    }

    private Answer open(String kind) {
        if (!opening.isEmpty()) {
            return opening.poll();
        }
        String ticket = "tiquete-" + ++tickets;
        orders.put(ticket, kind);
        return new Answer(201, "{\"tiqueteSolicitacao\":\"%s\",\"tEASegundos\":-1}".formatted(ticket));
    }

    private Answer token(Call call) {
        String expected = "Basic " + Base64.getEncoder().encodeToString(("cliente:" + CLIENT_SECRET).getBytes(StandardCharsets.UTF_8));
        if (!expected.equals(call.authorization()) || !"grant_type=client_credentials".equals(call.body())) {
            return new Answer(401, "{\"error\":\"invalid_client\"}");
        }
        String token = "token-" + ++tokens;
        validTokens.add("Bearer " + token);
        return new Answer(200, "{\"access_token\":\"%s\",\"token_type\":\"Bearer\",\"expires_in\":3600}".formatted(token));
    }
}
