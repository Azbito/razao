package dev.azbito.razao.fiscal.internal.calculator;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;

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
public class TaxCalculator {

    static final String SIMULATED_HEADER = "x-warning-dados-simulados";

    /** Status em que o corpo explica a rejeição. O 404 é NCM, NBS, CST ou cClassTrib que não existe na data. */
    private static final List<HttpStatus> EXPLAINED =
        List.of(HttpStatus.UNPROCESSABLE_CONTENT, HttpStatus.BAD_REQUEST, HttpStatus.NOT_FOUND);

    private final TaxCalculatorApi api;

    TaxCalculator(TaxCalculatorApi api) {
        this.api = api;
    }

    @Retryable(includes = {ResourceAccessException.class, HttpServerErrorException.class},
        maxRetries = 2, delay = 200, multiplier = 2, jitter = 50)
    @ConcurrencyLimit(32)
    public CalculationResult calculate(CalculationRequest operation, BigDecimal operationAmount) {
        try {
            var response = api.calculateStandardRegime(operation);
            boolean simulated = response.getHeaders().containsHeader(SIMULATED_HEADER);
            return CalculationMapper.map(response.getBody(), operationAmount, simulated);
        } catch (HttpClientErrorException e) {
            throw rejection(e);
        }
    }

    /** O texto da Receita vem em português e vai como argumento; o resto da mensagem segue o idioma do cliente. */
    private static BusinessRuleException rejection(HttpClientErrorException e) {
        List<?> details = List.of();
        String message = "HTTP " + e.getStatusCode().value();
        if (EXPLAINED.stream().anyMatch(e.getStatusCode()::isSameCodeAs)) {
            try {
                Map<?, ?> body = e.getResponseBodyAs(Map.class);
                if (body != null) {
                    if (body.get("detail") instanceof String detail) {
                        message = detail;
                    }
                    if (body.get("errors") instanceof List<?> errors) {
                        details = errors;
                    }
                }
            } catch (RuntimeException ignored) {
                details = List.of(e.getResponseBodyAsString());
            }
        }
        return new BusinessRuleException(ErrorCode.FIS_002, details, message);
    }
}
