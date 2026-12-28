package dev.azbito.razao.fiscal.internal.calculator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

/** O que o contador lê quando a calculadora da Receita recusa a operação. */
class TaxCalculatorTest {

    @Test
    void unknownCodeCarriesTheOfficialExplanation() {
        String explanation = "NCM de código 00000000 não encontrada para a data 2026-12-26";

        assertThat(arguments(HttpStatus.NOT_FOUND, Map.of("detail", explanation))).containsExactly(explanation);
    }

    @Test
    void withoutExplanationTheStatusRemains() {
        assertThat(arguments(HttpStatus.NOT_FOUND, Map.of("error", "Not Found"))).containsExactly("HTTP 404");
    }

    private static Object[] arguments(HttpStatus status, Map<String, String> body) {
        var error = HttpClientErrorException.create(status, status.getReasonPhrase(), HttpHeaders.EMPTY, new byte[0],
            StandardCharsets.UTF_8);
        error.setBodyConvertFunction(type -> body);
        var api = mock(TaxCalculatorApi.class);
        given(api.calculateStandardRegime(any())).willThrow(error);

        var rejection = catchThrowableOfType(BusinessRuleException.class,
            () -> new TaxCalculator(api).calculate(null, BigDecimal.TEN));
        assertThat(rejection.code()).isEqualTo(ErrorCode.FIS_002);
        return rejection.arguments();
    }
}
