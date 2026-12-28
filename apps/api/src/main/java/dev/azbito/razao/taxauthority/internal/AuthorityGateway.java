package dev.azbito.razao.taxauthority.internal;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.YearMonth;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

/** As quatro conversas com a Receita: entrar, pedir, perguntar se ficou pronto e baixar. */
interface AuthorityGateway {

    boolean simulated();

    Token authenticate(String clientId, String clientSecret);

    Ticket open(String token, Order order);

    Situation situation(String token, String ticket);

    /** @return o arquivo JSON pronto */
    byte[] download(String token, String ticket);

    /**
     * @param companyId a Receita não recebe; serve à simulação, que responde com as notas daqui
     * @param period    só no DARF
     * @param amount    só no DARF, para pagar uma parte; nulo paga tudo
     */
    record Order(AuthorityRequest.Kind kind, UUID companyId, String taxIdRoot, @Nullable YearMonth period, @Nullable BigDecimal amount) {
    }

    record Token(String value, Duration validity) {
    }

    /** @param estimate quanto a Receita acha que demora; nulo quando ela não sabe */
    record Ticket(String id, @Nullable Duration estimate) {
    }

    enum Progress { RUNNING, READY, FAILED }

    record Situation(Progress progress, @Nullable String errorCode, @Nullable String errorMessage) {
    }

    /** A Receita respondeu que não: repetir o mesmo pedido dá o mesmo resultado. */
    final class RefusedException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final String code;

        RefusedException(String code, @Nullable String message) {
            super(message);
            this.code = code;
        }

        String code() {
            return code;
        }
    }

    /** Token ou credencial não aceitos (401). */
    final class UnauthorizedException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    /** Passou da cota: 2 tokens por hora ou 4 consultas por dia (429). */
    final class QuotaExceededException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    /** Sem resposta ou com defeito do lado de lá: vale tentar de novo. */
    final class UnavailableException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        UnavailableException(String message, @Nullable Throwable cause) {
            super(message, cause);
        }
    }
}
