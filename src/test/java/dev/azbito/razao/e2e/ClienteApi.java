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
final class ClienteApi {

    static final String API = config("e2e.api", "E2E_API", "http://localhost:8080");
    static final String KEYCLOAK = config("e2e.keycloak", "E2E_KEYCLOAK", "http://localhost:8180");
    static final String KAFKA = config("e2e.kafka", "E2E_KAFKA", "localhost:29092");

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    static final JsonMapper JSON = JsonMapper.builder().build();

    record Resposta(int status, JsonNode corpo) {
        JsonNode json() {
            return corpo;
        }
    }

    private final String token;
    private final String idioma;

    private ClienteApi(String token, String idioma) {
        this.token = token;
        this.idioma = idioma;
    }

    /** Mesmo usuário pedindo as mensagens em outro idioma (Accept-Language). */
    ClienteApi emIdioma(String acceptLanguage) {
        return new ClienteApi(token, acceptLanguage);
    }

    /** Login real no Keycloak (password grant do cliente de desenvolvimento). */
    static ClienteApi comoUsuario(String usuario) {
        String form = "grant_type=password&client_id=razao-cli&username=" + enc(usuario) + "&password=razao";
        var req = HttpRequest.newBuilder(URI.create(KEYCLOAK + "/realms/razao/protocol/openid-connect/token"))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build();
        Resposta r = enviar(req);
        if (r.status() != 200) {
            throw new IllegalStateException("Login de " + usuario + " falhou: HTTP " + r.status() + " " + r.corpo());
        }
        return new ClienteApi(r.corpo().get("access_token").asString(), null);
    }

    static ClienteApi anonimo() {
        return new ClienteApi(null, null);
    }

    Resposta get(String caminho) {
        return enviar(base(caminho).GET().build());
    }

    Resposta post(String caminho, String json) {
        return enviar(base(caminho)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json))
            .build());
    }

    Resposta put(String caminho, String json) {
        return enviar(base(caminho)
            .header("Content-Type", "application/json")
            .PUT(HttpRequest.BodyPublishers.ofString(json))
            .build());
    }

    /** Corpo como texto (ex.: XML da NF-e). */
    String getTexto(String caminho) {
        try {
            var resp = HTTP.send(base(caminho).GET().build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200) {
                throw new IllegalStateException(caminho + " respondeu " + resp.statusCode() + ": " + resp.body());
            }
            return resp.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Falha chamando " + caminho, e);
        }
    }

    Resposta delete(String caminho) {
        return enviar(base(caminho).DELETE().build());
    }

    /** multipart/form-data montado na mão, como um navegador faria. */
    Resposta putArquivo(String caminho, String campo, String nomeArquivo, String contentType, byte[] conteudo) {
        String fronteira = "----razao" + UUID.randomUUID();
        byte[] inicio = ("--" + fronteira + "\r\n"
            + "Content-Disposition: form-data; name=\"" + campo + "\"; filename=\"" + nomeArquivo + "\"\r\n"
            + "Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8);
        byte[] fim = ("\r\n--" + fronteira + "--\r\n").getBytes(StandardCharsets.UTF_8);
        return enviar(base(caminho)
            .header("Content-Type", "multipart/form-data; boundary=" + fronteira)
            .PUT(HttpRequest.BodyPublishers.ofByteArrays(java.util.List.of(inicio, conteudo, fim)))
            .build());
    }

    /** Download direto de uma URL (ex.: URL assinada do bucket), sem token. */
    static HttpResponse<byte[]> baixar(String url) {
        try {
            return HTTP.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (Exception e) {
            throw new IllegalStateException("Falha baixando " + url, e);
        }
    }

    Resposta post(String caminho) {
        return enviar(base(caminho).POST(HttpRequest.BodyPublishers.noBody()).build());
    }

    private HttpRequest.Builder base(String caminho) {
        var b = HttpRequest.newBuilder(URI.create(API + caminho)).timeout(Duration.ofSeconds(30));
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        if (idioma != null) {
            b.header("Accept-Language", idioma);
        }
        return b;
    }

    private static Resposta enviar(HttpRequest req) {
        try {
            HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            String corpo = resp.body();
            JsonNode json = corpo == null || corpo.isBlank() ? JSON.nullNode() : JSON.readTree(corpo);
            return new Resposta(resp.statusCode(), json);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (Exception e) {
            throw new IllegalStateException("Falha chamando " + req.uri() + ". O sistema está no ar? (docker compose up -d --build --wait)", e);
        }
    }

    /** CNPJ numérico aleatório e válido, para cada execução não colidir com a anterior. */
    static String cnpjAleatorio() {
        var r = ThreadLocalRandom.current();
        var sb = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            sb.append(r.nextInt(10));
        }
        sb.append("0001");
        sb.append(dv(sb, new int[] {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2}));
        sb.append(dv(sb, new int[] {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2}));
        return sb.toString();
    }

    /** Chave de acesso fictícia de 44 dígitos (a calculadora não valida a chave). */
    static String chaveAleatoria() {
        var r = ThreadLocalRandom.current();
        var sb = new StringBuilder();
        for (int i = 0; i < 44; i++) {
            sb.append(r.nextInt(10));
        }
        return sb.toString();
    }

    private static int dv(CharSequence base, int[] pesos) {
        int soma = 0;
        for (int i = 0; i < pesos.length; i++) {
            soma += (base.charAt(i) - '0') * pesos[i];
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String config(String prop, String env, String padrao) {
        String v = System.getProperty(prop);
        if (v == null || v.isBlank()) {
            v = System.getenv(env);
        }
        return v == null || v.isBlank() ? padrao : v;
    }
}
