package dev.azbito.razao.taxauthority.internal;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.function.Supplier;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * API da apuração assistida da CBS, versão 2
 * (<a href="https://docs.receitafederal.gov.br/apuracao-cbs/guiaapiassincrona.html">guia oficial</a>).
 * Os nomes em português são os do contrato da Receita.
 */
class HttpAuthority implements AuthorityGateway {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM/yyyy");

    private final RestClient api;
    private final RestClient files;
    private final URI baseUrl;
    private final URI tokenUrl;

    HttpAuthority(RestClient.Builder builder, AuthorityProperties props) {
        var http = HttpClient.newBuilder().connectTimeout(props.connectTimeout()).followRedirects(HttpClient.Redirect.NEVER).build();
        var requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(props.readTimeout());
        this.baseUrl = props.baseUrl();
        this.tokenUrl = props.tokenUrl();
        this.api = builder.clone().baseUrl(baseUrl.toString()).requestFactory(requests).build();
        this.files = builder.clone().requestFactory(requests).build();
    }

    private record TokenAnswer(@JsonProperty("access_token") String accessToken, @JsonProperty("expires_in") @Nullable Long expiresIn) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record OrderBody(@JsonProperty("urlRetorno") String callbackUrl, @JsonProperty("pa") @Nullable String month,
                             @JsonProperty("opcaoPagamento") @Nullable String paymentOption,
                             @JsonProperty("valorDarfParcial") @Nullable BigDecimal partialAmount) {
    }

    private record TicketAnswer(@JsonProperty("tiqueteSolicitacao") String ticket, @JsonProperty("tEASegundos") @Nullable Long estimateSeconds) {
    }

    private record SituationAnswer(@JsonProperty("situacao") String situation, @JsonProperty("codigoErro") @Nullable String errorCode,
                                   @JsonProperty("mensagemErro") @Nullable String errorMessage) {
    }

    private record DownloadAnswer(@JsonProperty("urlAssinada") String signedUrl) {
    }

    private record ErrorAnswer(@JsonProperty("codigoErro") @Nullable String errorCode,
                               @JsonProperty("mensagemErro") @Nullable String errorMessage) {
    }

    @Override
    public boolean simulated() {
        return false;
    }

    @Override
    public Token authenticate(String clientId, String clientSecret) {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        TokenAnswer answer = call(() -> files.post().uri(tokenUrl)
            .headers(h -> h.setBasicAuth(clientId, clientSecret))
            .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
            .retrieve().body(TokenAnswer.class));
        return new Token(answer.accessToken(), Duration.ofSeconds(answer.expiresIn() == null ? 3600 : answer.expiresIn()));
    }

    @Override
    public Ticket open(String token, Order order) {
        String path = switch (order.kind()) {
            case CREDITS -> "creditos";
            case DEBITS -> "debitos";
            case PAYMENT_SLIP -> "pcont";
        };
        TicketAnswer answer = call(() -> api.post().uri(path + "/{root}", order.taxIdRoot())
            .headers(h -> h.setBearerAuth(token))
            .contentType(MediaType.APPLICATION_JSON).body(body(order))
            .retrieve().body(TicketAnswer.class));
        Long seconds = answer.estimateSeconds();
        return new Ticket(answer.ticket(), seconds == null || seconds < 0 ? null : Duration.ofSeconds(seconds));
    }

    /** Sem endereço de retorno: o aviso da Receita não tem assinatura, então quem pergunta somos nós. */
    private static OrderBody body(Order order) {
        YearMonth period = order.period();
        if (period == null) {
            return new OrderBody("", null, null, null);
        }
        return new OrderBody("", MONTH.format(period), order.amount() == null ? "PAGAMENTO_TOTAL" : "PAGAMENTO_PARCIAL", order.amount());
    }

    @Override
    public Situation situation(String token, String ticket) {
        SituationAnswer answer = call(() -> api.get().uri("situacao/{ticket}", ticket)
            .headers(h -> h.setBearerAuth(token)).accept(MediaType.APPLICATION_JSON)
            .retrieve().body(SituationAnswer.class));
        Progress progress = switch (answer.situation()) {
            case "CONCLUIDA" -> Progress.READY;
            case "PENDENTE", "EM_PROCESSAMENTO" -> Progress.RUNNING;
            default -> Progress.FAILED;
        };
        return new Situation(progress, answer.errorCode(), answer.errorMessage());
    }

    @Override
    public byte[] download(String token, String ticket) {
        DownloadAnswer answer = call(() -> api.get().uri("download/{ticket}", ticket)
            .headers(h -> h.setBearerAuth(token)).accept(MediaType.APPLICATION_JSON)
            .retrieve().body(DownloadAnswer.class));
        URI file = URI.create(answer.signedUrl());
        if (!baseUrl.getScheme().equals(file.getScheme())) {
            throw new UnavailableException("Endereço de download fora do esperado: " + file.getScheme() + "://" + file.getHost(), null);
        }
        // O endereço já vem assinado; mandar o token junto entregaria a credencial a outro servidor.
        return call(() -> files.get().uri(file).retrieve().body(byte[].class));
    }

    private static <T> T call(Supplier<@Nullable T> request) {
        try {
            T answer = request.get();
            if (answer == null) {
                throw new UnavailableException("A Receita respondeu sem conteúdo", null);
            }
            return answer;
        } catch (HttpClientErrorException e) {
            throw refusal(e);
        } catch (HttpServerErrorException | ResourceAccessException e) {
            throw new UnavailableException(String.valueOf(e.getMessage()), e);
        } catch (RestClientException e) {
            throw new UnavailableException("Resposta ilegível da Receita: " + e.getMessage(), e);
        }
    }

    private static RuntimeException refusal(HttpClientErrorException e) {
        HttpStatusCode status = e.getStatusCode();
        if (status.value() == 401) {
            return new UnauthorizedException();
        }
        if (status.value() == 429) {
            return new QuotaExceededException();
        }
        ErrorAnswer error;
        try {
            error = e.getResponseBodyAs(ErrorAnswer.class);
        } catch (RuntimeException unreadable) {
            error = null;
        }
        return error == null || error.errorCode() == null
            ? new RefusedException("HTTP_" + status.value(), null)
            : new RefusedException(error.errorCode(), error.errorMessage());
    }
}
