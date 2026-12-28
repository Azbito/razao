package dev.azbito.razao.e2e;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cliente HTTP "de fora" para os testes ponta a ponta: fala com o sistema rodando
 * (docker compose / Kubernetes) exatamente como um consumidor real faria.
 * Endereços configuráveis por -De2e.api=..., -De2e.keycloak=..., -De2e.kafka=... ou variáveis E2E_*.
 */
final class ApiClient {

    static final String API = config("e2e.api", "E2E_API", "http://localhost:8080");
    static final String KEYCLOAK = config("e2e.keycloak", "E2E_KEYCLOAK", "http://localhost:8180");
    static final String KAFKA = config("e2e.kafka", "E2E_KAFKA", "localhost:29092");

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    static final JsonMapper JSON = JsonMapper.builder().build();

    record Response(int status, JsonNode body) {
        JsonNode json() {
            return body;
        }
    }

    private final String token;
    private final String language;

    private ApiClient(String token, String language) {
        this.token = token;
        this.language = language;
    }

    /** Mesmo usuário pedindo as mensagens em outro idioma (Accept-Language). */
    ApiClient inLanguage(String acceptLanguage) {
        return new ApiClient(token, acceptLanguage);
    }

    /** Login real no Keycloak (password grant do cliente de desenvolvimento). */
    static ApiClient asUser(String user) {
        String form = "grant_type=password&client_id=razao-cli&username=" + enc(user) + "&password=razao";
        var req = HttpRequest.newBuilder(URI.create(KEYCLOAK + "/realms/razao/protocol/openid-connect/token"))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build();
        Response r = send(req);
        if (r.status() != 200) {
            throw new IllegalStateException("Login de " + user + " falhou: HTTP " + r.status() + " " + r.body());
        }
        return new ApiClient(r.body().get("access_token").asString(), null);
    }

    static ApiClient anonymous() {
        return new ApiClient(null, null);
    }

    Response get(String path) {
        return send(base(path).GET().build());
    }

    Response post(String path, String json) {
        return send(base(path)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json))
            .build());
    }

    Response put(String path, String json) {
        return send(base(path)
            .header("Content-Type", "application/json")
            .PUT(HttpRequest.BodyPublishers.ofString(json))
            .build());
    }

    /** Corpo como texto (ex.: XML da NF-e). */
    String getText(String path) {
        try {
            var resp = HTTP.send(base(path).GET().build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200) {
                throw new IllegalStateException(path + " respondeu " + resp.statusCode() + ": " + resp.body());
            }
            return resp.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Falha chamando " + path, e);
        }
    }

    Response delete(String path) {
        return send(base(path).DELETE().build());
    }

    /** multipart/form-data montado na mão, como um navegador faria. */
    Response putFile(String path, String field, String fileName, String contentType, byte[] content) {
        String boundary = "----razao" + UUID.randomUUID();
        byte[] start = ("--" + boundary + "\r\n"
            + "Content-Disposition: form-data; name=\"" + field + "\"; filename=\"" + fileName + "\"\r\n"
            + "Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8);
        byte[] end = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
        return send(base(path)
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .PUT(HttpRequest.BodyPublishers.ofByteArrays(java.util.List.of(start, content, end)))
            .build());
    }

    /** Download direto de uma URL (ex.: URL assinada do bucket), sem token. */
    static HttpResponse<byte[]> download(String url) {
        try {
            return HTTP.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (Exception e) {
            throw new IllegalStateException("Falha baixando " + url, e);
        }
    }

    Response post(String path) {
        return send(base(path).POST(HttpRequest.BodyPublishers.noBody()).build());
    }

    private HttpRequest.Builder base(String path) {
        var b = HttpRequest.newBuilder(URI.create(API + path)).timeout(Duration.ofSeconds(30));
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        if (language != null) {
            b.header("Accept-Language", language);
        }
        return b;
    }

    private static Response send(HttpRequest req) {
        try {
            HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            String body = resp.body();
            JsonNode json = body == null || body.isBlank() ? JSON.nullNode() : JSON.readTree(body);
            return new Response(resp.statusCode(), json);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (Exception e) {
            throw new IllegalStateException("Falha chamando " + req.uri() + ". O sistema está no ar? (docker compose up -d --build --wait)", e);
        }
    }

    /** CNPJ numérico aleatório e válido, para cada execução não colidir com a anterior. */
    static String randomTaxId() {
        var r = ThreadLocalRandom.current();
        var sb = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            sb.append(r.nextInt(10));
        }
        sb.append("0001");
        sb.append(checkDigit(sb, new int[] {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2}));
        sb.append(checkDigit(sb, new int[] {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2}));
        return sb.toString();
    }

    /** Chave de acesso de uma NF-e que não existe, com CNPJ e dígito verificador corretos. */
    static String randomKey(String yearMonth, int number) {
        String base = "35" + yearMonth + randomTaxId() + "55" + "001" + "%09d".formatted(number) + "1"
            + "%08d".formatted(ThreadLocalRandom.current().nextInt(100_000_000));
        int sum = 0;
        for (int i = 0; i < base.length(); i++) {
            sum += (base.charAt(base.length() - 1 - i) - '0') * (2 + i % 8);
        }
        int remainder = sum % 11;
        return base + (remainder < 2 ? 0 : 11 - remainder);
    }

    private static int checkDigit(CharSequence base, int[] weights) {
        int sum = 0;
        for (int i = 0; i < weights.length; i++) {
            sum += (base.charAt(i) - '0') * weights[i];
        }
        int remainder = sum % 11;
        return remainder < 2 ? 0 : 11 - remainder;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String config(String prop, String env, String fallback) {
        String v = System.getProperty(prop);
        if (v == null || v.isBlank()) {
            v = System.getenv(env);
        }
        return v == null || v.isBlank() ? fallback : v;
    }
}
