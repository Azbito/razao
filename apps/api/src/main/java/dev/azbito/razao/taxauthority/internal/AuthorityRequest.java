package dev.azbito.razao.taxauthority.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.taxauthority.internal.AuthorityFiles.PaymentSlip;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

/** Um pedido à Receita, do clique até a resposta. */
@Entity
@Table(name = "authority_request")
class AuthorityRequest {

    /** CREDITS e DEBITS trazem o extrato das compras e das vendas; PAYMENT_SLIP, o DARF da CBS de um mês. */
    enum Kind { CREDITS, DEBITS, PAYMENT_SLIP }

    /** REQUESTED ainda não chegou à Receita; WAITING tem tíquete e espera o arquivo. */
    enum Status { REQUESTED, WAITING, DONE, FAILED }

    @Id
    private UUID id;
    @Column(name = "tenant_id", updatable = false)
    private UUID tenantId;
    @Column(name = "company_id", updatable = false)
    private UUID companyId;
    @Column(name = "tax_id_root", updatable = false)
    private String taxIdRoot;
    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private Kind kind;
    @Enumerated(EnumType.STRING)
    private Status status;
    @Column(updatable = false)
    private LocalDate period;
    @Column(updatable = false)
    private BigDecimal amount;
    private String ticket;
    @Column(name = "requested_at", updatable = false)
    private Instant requestedAt;
    @Column(name = "requested_by", updatable = false)
    private String requestedBy;
    @Column(name = "finished_at")
    private Instant finishedAt;
    @Column(name = "error_code")
    private String errorCode;
    @Column(name = "error_message")
    private String errorMessage;
    private Integer documents;
    @Column(name = "confirmed_credits")
    private Integer confirmedCredits;
    @JdbcTypeCode(SqlTypes.JSON)
    private PaymentSlip slip;
    @Version
    private Long version;

    protected AuthorityRequest() {
    }

    static AuthorityRequest of(CompanyInfo company, Kind kind, @Nullable YearMonth period, @Nullable BigDecimal amount,
                               Instant at, String by) {
        var r = new AuthorityRequest();
        r.id = UUID.randomUUID();
        r.tenantId = company.tenantId();
        r.companyId = company.id();
        r.taxIdRoot = company.taxIdRoot();
        r.kind = kind;
        r.status = Status.REQUESTED;
        r.period = period == null ? null : period.atDay(1);
        r.amount = amount;
        r.requestedAt = at;
        r.requestedBy = by;
        return r;
    }

    void opened(String ticket) {
        this.ticket = ticket;
        this.status = Status.WAITING;
    }

    void received(int documents, int confirmedCredits, Instant at) {
        this.documents = documents;
        this.confirmedCredits = confirmedCredits;
        finish(Status.DONE, at);
    }

    void received(PaymentSlip slip, Instant at) {
        this.slip = slip;
        finish(Status.DONE, at);
    }

    void failed(String code, @Nullable String message, Instant at) {
        this.errorCode = cut(code, 80);
        this.errorMessage = cut(message, 500);
        finish(Status.FAILED, at);
    }

    private void finish(Status status, Instant at) {
        this.status = status;
        this.finishedAt = at;
    }

    private static @Nullable String cut(@Nullable String text, int max) {
        return text == null || text.length() <= max ? text : text.substring(0, max);
    }

    boolean finished() {
        return status == Status.DONE || status == Status.FAILED;
    }

    AuthorityGateway.Order order() {
        return new AuthorityGateway.Order(kind, companyId, taxIdRoot, period == null ? null : YearMonth.from(period), amount);
    }

    UUID id() {
        return id;
    }

    UUID companyId() {
        return companyId;
    }

    String taxIdRoot() {
        return taxIdRoot;
    }

    Kind kind() {
        return kind;
    }

    @Nullable String ticket() {
        return ticket;
    }

    Instant requestedAt() {
        return requestedAt;
    }

    @Nullable String errorCode() {
        return errorCode;
    }

    @Nullable String errorMessage() {
        return errorMessage;
    }

    /**
     * @param documents        notas que vieram no extrato
     * @param confirmedCredits créditos que este extrato confirmou
     */
    record View(UUID id, Kind kind, Status status, @Nullable YearMonth period, @Nullable BigDecimal amount, Instant requestedAt,
                String requestedBy, @Nullable Instant finishedAt, @Nullable String errorCode, @Nullable String errorMessage,
                @Nullable Integer documents, @Nullable Integer confirmedCredits, @Nullable PaymentSlip slip) {
    }

    /** @param message texto do erro no idioma de quem lê */
    View view(@Nullable String message) {
        return new View(id, kind, status, period == null ? null : YearMonth.from(period), amount, requestedAt, requestedBy, finishedAt,
            errorCode, message, documents, confirmedCredits, slip);
    }
}
