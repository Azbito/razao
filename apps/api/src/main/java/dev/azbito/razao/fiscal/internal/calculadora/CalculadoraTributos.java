package dev.azbito.razao.fiscal.internal.calculadora;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.RegraDeNegocioException;

import org.springframework.http.HttpStatus;
import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

/**
 * Fachada da calculadora com resiliência nativa do Spring Framework 7:
 * <ul>
 *   <li>{@code @Retryable}: só repete falha de rede e 5xx, com backoff exponencial e jitter.
 *       Erro 4xx (entrada inválida) nunca é repetido.</li>
 *   <li>{@code @ConcurrencyLimit}: bulkhead. Limita chamadas simultâneas para não derrubar a
 *       calculadora num pico de importação de notas.</li>
 * </ul>
 */
@Component
public class CalculadoraTributos {

    static final String HEADER_SIMULADO = "x-warning-dados-simulados";

    private final CalculadoraTributosApi api;

    CalculadoraTributos(CalculadoraTributosApi api) {
        this.api = api;
    }

    @Retryable(includes = {ResourceAccessException.class, HttpServerErrorException.class},
        maxRetries = 2, delay = 200, multiplier = 2, jitter = 50)
    @ConcurrencyLimit(32)
    public ResultadoCalculo calcular(OperacaoCalculo operacao, BigDecimal valorOperacao) {
        try {
            var resposta = api.calcularRegimeGeral(operacao);
            boolean simulado = resposta.getHeaders().containsHeader(HEADER_SIMULADO);
            return MapeadorResultado.mapear(resposta.getBody(), valorOperacao, simulado);
        } catch (HttpClientErrorException e) {
            throw rejeicao(e);
        }
    }

    /** O texto da Receita vem em português e vai como argumento; o resto da mensagem segue o idioma do cliente. */
    private static RegraDeNegocioException rejeicao(HttpClientErrorException e) {
        List<?> detalhes = List.of();
        String mensagem = "HTTP " + e.getStatusCode().value();
        if (e.getStatusCode().isSameCodeAs(HttpStatus.UNPROCESSABLE_CONTENT) || e.getStatusCode().isSameCodeAs(HttpStatus.BAD_REQUEST)) {
            try {
                Map<?, ?> corpo = e.getResponseBodyAs(Map.class);
                if (corpo != null) {
                    if (corpo.get("detail") instanceof String detalhe) {
                        mensagem = detalhe;
                    }
                    if (corpo.get("errors") instanceof List<?> erros) {
                        detalhes = erros;
                    }
                }
            } catch (RuntimeException ignorado) {
                detalhes = List.of(e.getResponseBodyAsString());
            }
        }
        return new RegraDeNegocioException(CodigoErro.FIS_002, detalhes, mensagem);
    }
}
