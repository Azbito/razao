package dev.azbito.razao.invoicing.internal.nfse;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import com.fasterxml.jackson.annotation.JsonProperty;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.invoicing.internal.nfe.SefazTls;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * SEFIN Nacional de verdade: REST com o certificado da empresa na conexão, e o XML compactado em Base64
 * dentro do JSON.
 */
public final class HttpSefin implements ServiceInvoiceGateway {

    private static final Logger log = LoggerFactory.getLogger(HttpSefin.class);
    private static final int MAX_XML = 5 * 1024 * 1024;
    /** Já existe NFS-e para esta declaração; já existe evento com este identificador. */
    private static final Set<String> ALREADY_RECEIVED = Set.of("E0014", "E0802");
    /** A produção responde com a primeira letra maiúscula, e a documentação diz minúscula. */
    private static final JsonMapper JSON = JsonMapper.builder()
        .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .build();

    private final Map<Environment, URI> addresses;
    private final SefazTls tls;
    private final Duration connectTimeout;
    private final Duration readTimeout;

    /** @param addresses endereço base de cada ambiente, terminado em barra */
    public HttpSefin(Map<Environment, URI> addresses, SefazTls tls, Duration connectTimeout, Duration readTimeout) {
        this.addresses = Map.copyOf(addresses);
        this.tls = tls;
        this.connectTimeout = connectTimeout;
        this.readTimeout = readTimeout;
    }

    record Problem(@JsonProperty("mensagem") @Nullable String message, @JsonProperty("codigo") @Nullable String code,
                   @JsonProperty("descricao") @Nullable String description, @JsonProperty("complemento") @Nullable String detail) {

        String text() {
            return Stream.of(description, message, detail).filter(s -> s != null && !s.isBlank()).distinct()
                .collect(Collectors.joining(". "));
        }
    }

    /** Os campos que interessam de todas as respostas. */
    record Answer(@JsonProperty("chaveAcesso") @Nullable String accessKey, @JsonProperty("nfseXmlGZipB64") @Nullable String packedInvoice,
                  @JsonProperty("eventoXmlGZipB64") @Nullable String packedEvent, @JsonProperty("erros") @Nullable List<Problem> errors,
                  @JsonProperty("erro") @Nullable Problem error) {

        List<Problem> problems() {
            return errors != null && !errors.isEmpty() ? errors : error == null ? List.of() : List.of(error);
        }
    }

    private record Response(int status, Answer body) {
    }

    @Override
    public Reply issue(Caller caller, String signedDeclaration) {
        return reply(call(caller, "nfse", Map.of("dpsXmlGZipB64", pack(signedDeclaration))), true);
    }

    @Override
    public Optional<String> find(Caller caller, String declarationId) {
        var declaration = call(caller, "dps/" + declarationId, null);
        if (declaration.status() == 404) {
            return Optional.empty();
        }
        String key = required(declaration, declaration.body().accessKey());
        var invoice = call(caller, "nfse/" + key, null);
        return Optional.of(unpack(required(invoice, invoice.body().packedInvoice())));
    }

    @Override
    public Reply cancel(Caller caller, String accessKey, String signedRequest) {
        return reply(call(caller, "nfse/" + accessKey + "/eventos", Map.of("pedidoRegistroEventoXmlGZipB64", pack(signedRequest))), false);
    }

    @Override
    public Optional<String> findCancellation(Caller caller, String accessKey) {
        var event = call(caller, "nfse/" + accessKey + "/eventos/" + DeclarationXml.CANCELLATION + "/1", null);
        return event.status() == 404 ? Optional.empty()
            : Optional.of(unpack(required(event, event.body().packedEvent())));
    }

    @Override
    public boolean simulated() {
        return false;
    }

    private static Reply reply(Response response, boolean invoice) {
        var problems = response.body().problems();
        if (response.status() == 400 && !problems.isEmpty()) {
            var known = problems.stream().filter(p -> p.code() != null && ALREADY_RECEIVED.contains(p.code())).findFirst();
            if (known.isPresent()) {
                return new Reply.AlreadyReceived(known.get().code(), known.get().text());
            }
            String code = Optional.ofNullable(problems.getFirst().code()).orElse("400");
            return new Reply.Refused(code, problems.stream().map(Problem::text).filter(t -> !t.isEmpty()).distinct()
                .collect(Collectors.joining(" / ")));
        }
        return new Reply.Accepted(unpack(required(response,
            invoice ? response.body().packedInvoice() : response.body().packedEvent())));
    }

    /** Só 200 e 201 com o conteúdo esperado são resposta. O resto é tratado como "não se sabe". */
    private static String required(Response response, @Nullable String content) {
        if (response.status() / 100 != 2 || content == null || content.isBlank()) {
            throw new SefinUnavailableException("SEFIN Nacional respondeu HTTP %d %s".formatted(response.status(),
                response.body().problems().stream().map(p -> p.code() + " " + p.text()).collect(Collectors.joining(" / "))), null);
        }
        return content;
    }

    private Response call(Caller caller, String path, @Nullable Map<String, String> body) {
        URI address = addresses.get(caller.environment()).resolve(path);
        var request = HttpRequest.newBuilder(address).timeout(readTimeout).header("Accept", "application/json");
        if (body != null) {
            request.header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        }
        long start = System.nanoTime();
        // Uma conexão por chamada: ela carrega a identidade da empresa e não pode ser reaproveitada por outra.
        try (var client = HttpClient.newBuilder().sslContext(tls.context(caller.certificate())).connectTimeout(connectTimeout)
                .version(HttpClient.Version.HTTP_1_1).followRedirects(HttpClient.Redirect.NEVER).build()) {
            var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            log.info("SEFIN {} {} {} em {} ms", body == null ? "GET" : "POST", path.split("/")[0], response.statusCode(),
                Duration.ofNanos(System.nanoTime() - start).toMillis());
            return new Response(response.statusCode(), parse(response.statusCode(), response.body()));
        } catch (IOException e) {
            throw new SefinUnavailableException("Sem resposta de " + address.getHost() + ": " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SefinUnavailableException("Chamada interrompida", e);
        }
    }

    /** Página de erro do servidor não é JSON: vale o código HTTP. */
    private static Answer parse(int status, String body) {
        try {
            Answer answer = body.isBlank() ? null : JSON.readValue(body, Answer.class);
            return answer == null ? new Answer(null, null, null, null, null) : answer;
        } catch (JacksonException e) {
            if (status / 100 == 2) {
                throw new SefinUnavailableException("Resposta ilegível da SEFIN Nacional", e);
            }
            return new Answer(null, null, null, null, null);
        }
    }

    static String pack(String xml) {
        var out = new ByteArrayOutputStream();
        try (var gzip = new GZIPOutputStream(out)) {
            gzip.write(xml.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Base64.getEncoder().encodeToString(out.toByteArray());
    }

    static String unpack(String packed) {
        try (var gzip = new GZIPInputStream(new ByteArrayInputStream(Base64.getMimeDecoder().decode(packed)))) {
            byte[] xml = gzip.readNBytes(MAX_XML + 1);
            if (xml.length > MAX_XML) {
                throw new SefinUnavailableException("XML grande demais na resposta da SEFIN Nacional", null);
            }
            return new String(xml, StandardCharsets.UTF_8);
        } catch (IOException | IllegalArgumentException e) {
            throw new SefinUnavailableException("XML ilegível na resposta da SEFIN Nacional", e);
        }
    }
}
