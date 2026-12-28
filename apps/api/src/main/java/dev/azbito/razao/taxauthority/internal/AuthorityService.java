package dev.azbito.razao.taxauthority.internal;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.fiscal.CollectionCalendar;
import dev.azbito.razao.platform.clock.BusinessCalendar;
import dev.azbito.razao.platform.errors.ApplicationException;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.Messages;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;
import dev.azbito.razao.platform.errors.UnavailableDependencyException;
import dev.azbito.razao.platform.jobs.WorkQueue;
import dev.azbito.razao.platform.secrets.SecretBox;
import dev.azbito.razao.platform.tenancy.TenantContext;
import dev.azbito.razao.taxauthority.internal.AuthorityGateway.QuotaExceededException;
import dev.azbito.razao.taxauthority.internal.AuthorityGateway.RefusedException;
import dev.azbito.razao.taxauthority.internal.AuthorityGateway.Token;
import dev.azbito.razao.taxauthority.internal.AuthorityGateway.UnauthorizedException;
import dev.azbito.razao.taxauthority.internal.AuthorityGateway.UnavailableException;
import dev.azbito.razao.taxauthority.internal.AuthorityRequest.Kind;
import org.jspecify.annotations.Nullable;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Credencial da empresa na Receita e os pedidos feitos com ela. */
@Service
class AuthorityService {

    /** Cota da Receita: quatro extratos de cada tipo por dia, por credencial. O DARF não conta. */
    static final int DAILY_QUOTA = 4;

    private final AuthorityCredentialRepository credentials;
    private final AuthorityRequestRepository requests;
    private final AuthorityGateway authority;
    private final AuthorityTokens tokens;
    private final CompanyDirectory companies;
    private final CollectionCalendar collection;
    private final BusinessCalendar calendar;
    private final SecretBox secrets;
    private final WorkQueue queue;
    private final TransactionTemplate transaction;
    private final Messages messages;
    private final Clock clock;

    AuthorityService(AuthorityCredentialRepository credentials, AuthorityRequestRepository requests, AuthorityGateway authority,
                     AuthorityTokens tokens, CompanyDirectory companies, CollectionCalendar collection, BusinessCalendar calendar,
                     SecretBox secrets, WorkQueue queue, TransactionTemplate transaction, Messages messages, Clock clock) {
        this.credentials = credentials;
        this.requests = requests;
        this.authority = authority;
        this.tokens = tokens;
        this.companies = companies;
        this.collection = collection;
        this.calendar = calendar;
        this.secrets = secrets;
        this.queue = queue;
        this.transaction = transaction;
        this.messages = messages;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ credencial

    @Transactional(readOnly = true)
    public AuthorityCredential.View credential(UUID companyId) {
        return stored(companies.require(companyId)).view(authority.simulated());
    }

    /** Só guarda credencial que a Receita aceitou. O primeiro extrato já sai pedido, e daí em diante um por dia. */
    public AuthorityCredential.View save(UUID companyId, AuthorityCredential.NewCredential request) {
        var company = companies.require(companyId);
        String clientId = request.clientId().strip();
        String clientSecret = request.clientSecret().strip();
        Token token = authenticate(clientId, clientSecret);
        return transaction.execute(_ -> {
            var credential = credentials.findByTaxIdRoot(company.taxIdRoot()).orElseGet(() -> AuthorityCredential.of(company));
            credential.replace(companyId, clientId, secrets.seal(clientSecret, AuthorityTokens.secretContext(credential)),
                clock.instant(), TenantContext.actor().name());
            credentials.saveAndFlush(credential);
            tokens.keep(credential, token);
            queue.schedule(DailyCheck.KIND, credential.id(), DailyCheck.untilTomorrow(clock.instant(), credential.id()));
            requestStatements(company);
            return credential.view(authority.simulated());
        });
    }

    private Token authenticate(String clientId, String clientSecret) {
        try {
            return authority.authenticate(clientId, clientSecret);
        } catch (UnauthorizedException | RefusedException e) {
            throw new BusinessRuleException(ErrorCode.REC_002).at("clientSecret");
        } catch (QuotaExceededException e) {
            throw new ApplicationException(ErrorCode.REC_005);
        } catch (UnavailableException e) {
            throw new UnavailableDependencyException(ErrorCode.REC_003, e);
        }
    }

    @Transactional
    public void remove(UUID companyId) {
        var credential = stored(companies.require(companyId));
        queue.done(DailyCheck.KIND, credential.id());
        credentials.delete(credential);
    }

    private AuthorityCredential stored(CompanyInfo company) {
        return credentials.findByTaxIdRoot(company.taxIdRoot())
            .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.REC_001, company.legalName()));
    }

    // ------------------------------------------------------------------ pedidos

    /** Pedido igual ainda sem resposta volta como está, sem gastar a cota. */
    @Transactional
    public AuthorityRequest.View request(UUID companyId, Kind kind, @Nullable YearMonth period, @Nullable BigDecimal amount) {
        var company = companies.require(companyId);
        stored(company);
        if (kind == Kind.PAYMENT_SLIP) {
            requirePayable(period);
        }
        var running = requests.findRunning(company.taxIdRoot(), kind, period == null ? null : period.atDay(1));
        if (running.isPresent()) {
            return view(running.get());
        }
        if (kind != Kind.PAYMENT_SLIP && usedToday(company.taxIdRoot(), kind) >= DAILY_QUOTA) {
            throw new BusinessRuleException(ErrorCode.REC_004, DAILY_QUOTA);
        }
        return view(start(company, kind, period, amount));
    }

    /** O extrato de todo dia. */
    @Transactional
    public void requestDaily(UUID credentialId, Duration untilNext) {
        // Agendar de novo zera as tentativas: rodar todo dia não é estar emperrado.
        queue.schedule(DailyCheck.KIND, credentialId, untilNext);
        credentials.findById(credentialId).ifPresent(credential -> requestStatements(companies.require(credential.companyId())));
    }

    /** Compras e vendas. Pula o que já está rodando e o que já gastou a cota. */
    private void requestStatements(CompanyInfo company) {
        for (Kind kind : List.of(Kind.CREDITS, Kind.DEBITS)) {
            if (requests.findRunning(company.taxIdRoot(), kind, null).isEmpty()
                && usedToday(company.taxIdRoot(), kind) < DAILY_QUOTA) {
                start(company, kind, null, null);
            }
        }
    }

    private AuthorityRequest start(CompanyInfo company, Kind kind, @Nullable YearMonth period, @Nullable BigDecimal amount) {
        var request = requests.saveAndFlush(AuthorityRequest.of(company, kind, period, amount, clock.instant(),
            TenantContext.actor().name()));
        queue.schedule(RequestWork.KIND, request.id(), Duration.ZERO);
        return request;
    }

    private void requirePayable(@Nullable YearMonth period) {
        if (period == null || !collection.collected(period) || period.isAfter(YearMonth.from(calendar.today()))) {
            throw new BusinessRuleException(ErrorCode.REC_006, collection.start().toString()).at("period");
        }
    }

    private long usedToday(String root, Kind kind) {
        Instant midnight = calendar.today().atStartOfDay(BusinessCalendar.ZONE).toInstant();
        return requests.countByTaxIdRootAndKindAndTicketNotNullAndRequestedAtGreaterThanEqual(root, kind, midnight);
    }

    @Transactional(readOnly = true)
    public List<AuthorityRequest.View> recent(UUID companyId) {
        return requests.findTop20ByTaxIdRootOrderByRequestedAtDescIdAsc(companies.require(companyId).taxIdRoot()).stream()
            .map(this::view).toList();
    }

    /** Erro nosso sai no idioma de quem lê; o da Receita, como ela escreveu. */
    private AuthorityRequest.View view(AuthorityRequest request) {
        String message = Optional.ofNullable(request.errorCode()).filter(code -> code.startsWith("REC-"))
            .map(code -> messages.text(ErrorCode.valueOf(code.replace('-', '_')), LocaleContextHolder.getLocale(), DAILY_QUOTA))
            .orElse(request.errorMessage());
        return request.view(message);
    }
}
