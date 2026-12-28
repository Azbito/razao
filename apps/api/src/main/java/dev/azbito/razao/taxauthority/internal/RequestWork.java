package dev.azbito.razao.taxauthority.internal;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import dev.azbito.razao.fiscal.AuthorityStatement;
import dev.azbito.razao.fiscal.OperationType;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.jobs.WorkHandler;
import dev.azbito.razao.platform.jobs.WorkRunner;
import dev.azbito.razao.taxauthority.internal.AuthorityGateway.QuotaExceededException;
import dev.azbito.razao.taxauthority.internal.AuthorityGateway.RefusedException;
import dev.azbito.razao.taxauthority.internal.AuthorityGateway.Situation;
import dev.azbito.razao.taxauthority.internal.AuthorityGateway.UnauthorizedException;
import dev.azbito.razao.taxauthority.internal.AuthorityGateway.UnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Leva o pedido à Receita, espera o arquivo e guarda o que veio. Cair no meio não perde nada: o tíquete
 * fica gravado, e pedir duas vezes o mesmo extrato ou o mesmo DARF não muda nada na Receita.
 */
@Component
class RequestWork implements WorkHandler {

    static final String KIND = "AUTHORITY_REQUEST";
    private static final Logger log = LoggerFactory.getLogger(RequestWork.class);
    private static final Duration SHORTEST_WAIT = Duration.ofSeconds(5);
    private static final Duration LONGEST_WAIT = Duration.ofMinutes(15);
    /** A Receita desiste em 4 horas. Depois de um dia sem conclusão, quem desiste somos nós. */
    private static final Duration GIVE_UP_AFTER = Duration.ofDays(1);

    private final AuthorityRequestRepository requests;
    private final AuthorityCredentialRepository credentials;
    private final AuthorityGateway authority;
    private final AuthorityTokens tokens;
    private final AuthorityStatement statement;
    private final TransactionTemplate transaction;
    private final Clock clock;

    RequestWork(AuthorityRequestRepository requests, AuthorityCredentialRepository credentials, AuthorityGateway authority,
                AuthorityTokens tokens, AuthorityStatement statement, TransactionTemplate transaction, Clock clock) {
        this.requests = requests;
        this.credentials = credentials;
        this.authority = authority;
        this.tokens = tokens;
        this.statement = statement;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public Optional<Duration> run(UUID requestId, int attempt) {
        var request = requests.findById(requestId).orElse(null);
        if (request == null || request.finished()) {
            return Optional.empty();
        }
        var credential = credentials.findByTaxIdRoot(request.taxIdRoot()).orElse(null);
        if (credential == null) {
            return fail(requestId, ErrorCode.REC_007.code(), null);
        }
        try {
            return advance(request, tokens.current(credential), attempt);
        } catch (UnauthorizedException e) {
            // Token vencido antes da hora se resolve com outro. Token novo recusado é credencial cancelada.
            return tokens.discard(credential) ? Optional.of(SHORTEST_WAIT) : fail(requestId, ErrorCode.REC_002.code(), null);
        } catch (QuotaExceededException e) {
            return fail(requestId, (request.ticket() == null ? ErrorCode.REC_004 : ErrorCode.REC_005).code(), null);
        } catch (RefusedException e) {
            return fail(requestId, e.code(), e.getMessage());
        } catch (UnavailableException e) {
            log.warn("Pedido {} à Receita sem resposta: {}", requestId, e.getMessage());
            return retry(request, attempt);
        }
    }

    private Optional<Duration> advance(AuthorityRequest request, String token, int attempt) {
        if (request.ticket() == null) {
            var ticket = authority.open(token, request.order());
            update(request.id(), r -> r.opened(ticket.id()));
            return Optional.of(within(ticket.estimate() == null ? Duration.ofSeconds(30) : ticket.estimate()));
        }
        Situation situation = authority.situation(token, request.ticket());
        return switch (situation.progress()) {
            case RUNNING -> retry(request, attempt);
            case FAILED -> fail(request.id(), Optional.ofNullable(situation.errorCode()).orElse("ERRO"), situation.errorMessage());
            case READY -> receive(request, authority.download(token, request.ticket()));
        };
    }

    private Optional<Duration> receive(AuthorityRequest request, byte[] file) {
        if (request.kind() == AuthorityRequest.Kind.PAYMENT_SLIP) {
            var slip = AuthorityFiles.slip(file);
            update(request.id(), r -> r.received(slip, clock.instant()));
            return Optional.empty();
        }
        var type = request.kind() == AuthorityRequest.Kind.CREDITS ? OperationType.PURCHASE : OperationType.SALE;
        var content = AuthorityFiles.statement(file);
        update(request.id(), r -> {
            int confirmed = statement.replace(r.companyId(), type, content.generatedAt(), content.lines());
            r.received(content.lines().size(), confirmed, clock.instant());
            log.info("Extrato {} da raiz {}: {} notas, {} créditos confirmados", r.kind(), r.taxIdRoot(), content.lines().size(), confirmed);
        });
        return Optional.empty();
    }

    private Optional<Duration> retry(AuthorityRequest request, int attempt) {
        if (request.requestedAt().plus(GIVE_UP_AFTER).isBefore(clock.instant())) {
            return fail(request.id(), ErrorCode.REC_003.code(), null);
        }
        return Optional.of(within(WorkRunner.backoff(attempt)));
    }

    private Optional<Duration> fail(UUID requestId, String code, String message) {
        log.info("Pedido {} à Receita terminou sem resultado: {} {}", requestId, code, message);
        update(requestId, r -> r.failed(code, message, clock.instant()));
        return Optional.empty();
    }

    private void update(UUID requestId, Consumer<AuthorityRequest> change) {
        transaction.executeWithoutResult(_ -> requests.findById(requestId).filter(r -> !r.finished()).ifPresent(change));
    }

    private static Duration within(Duration wait) {
        return wait.compareTo(SHORTEST_WAIT) < 0 ? SHORTEST_WAIT : wait.compareTo(LONGEST_WAIT) > 0 ? LONGEST_WAIT : wait;
    }
}
