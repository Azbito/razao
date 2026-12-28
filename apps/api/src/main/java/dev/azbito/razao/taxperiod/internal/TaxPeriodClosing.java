package dev.azbito.razao.taxperiod.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.fiscal.TaxTotals;
import dev.azbito.razao.taxperiod.TaxPeriodClosed;
import dev.azbito.razao.taxperiod.TaxPeriodReopened;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Fotografia de um mês fechado. Os valores nunca mudam (o banco recusa): reabrir só marca a linha,
 * e fechar de novo cria outra.
 */
@Entity
@Table(name = "tax_period_closing")
class TaxPeriodClosing {

    enum Status { CLOSED, REOPENED }

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "tax_id_root", nullable = false, updatable = false)
    private String taxIdRoot;

    @Column(name = "head_company_id", nullable = false, updatable = false)
    private UUID headCompanyId;

    @Column(nullable = false, updatable = false)
    private LocalDate period;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.CLOSED;

    @Column(nullable = false, updatable = false)
    private boolean collected;

    @Column(name = "document_count", nullable = false, updatable = false)
    private int documentCount;

    @Column(name = "debit_cbs", nullable = false, updatable = false)
    private BigDecimal debitCbs;

    @Column(name = "credit_cbs", nullable = false, updatable = false)
    private BigDecimal creditCbs;

    @Column(name = "carried_cbs", nullable = false, updatable = false)
    private BigDecimal carriedCbs;

    @Column(name = "debit_ibs", nullable = false, updatable = false)
    private BigDecimal debitIbs;

    @Column(name = "credit_ibs", nullable = false, updatable = false)
    private BigDecimal creditIbs;

    @Column(name = "carried_ibs", nullable = false, updatable = false)
    private BigDecimal carriedIbs;

    @Column(name = "selective_tax", nullable = false, updatable = false)
    private BigDecimal selectiveTax;

    @Column(name = "pending_credit_cbs", nullable = false, updatable = false)
    private BigDecimal pendingCreditCbs;

    @Column(name = "pending_credit_ibs", nullable = false, updatable = false)
    private BigDecimal pendingCreditIbs;

    @Column(name = "closed_at", nullable = false, updatable = false)
    private Instant closedAt;

    @Column(name = "closed_by", nullable = false, updatable = false)
    private String closedBy;

    @Column(name = "reopened_at")
    private Instant reopenedAt;

    @Column(name = "reopened_by")
    private String reopenedBy;

    @Column(name = "reopen_reason")
    private String reopenReason;

    @OneToMany(mappedBy = "closing", cascade = CascadeType.PERSIST)
    private List<TaxPeriodClosingCompany> companies = new ArrayList<>();

    @Version
    private Long version;

    protected TaxPeriodClosing() {
    }

    static TaxPeriodClosing close(UUID tenantId, String taxIdRoot, UUID headCompanyId, YearMonth period, TaxBalance balance,
                                  TaxTotals.Pending pending, List<TaxTotals.Totals> byCompany, TaxTotals.Simplified simplified,
                                  Instant at, String by) {
        var c = new TaxPeriodClosing();
        c.id = UUID.randomUUID();
        c.tenantId = tenantId;
        c.taxIdRoot = taxIdRoot;
        c.headCompanyId = headCompanyId;
        c.period = period.atDay(1);
        c.collected = balance.collected();
        c.documentCount = balance.documents();
        c.debitCbs = balance.debitCbs();
        c.creditCbs = balance.creditCbs();
        c.carriedCbs = balance.carriedCbs();
        c.debitIbs = balance.debitIbs();
        c.creditIbs = balance.creditIbs();
        c.carriedIbs = balance.carriedIbs();
        c.selectiveTax = balance.selectiveTax();
        c.pendingCreditCbs = pending.cbs();
        c.pendingCreditIbs = pending.ibs();
        c.closedAt = at;
        c.closedBy = by;
        byCompany.forEach(t -> c.companies.add(new TaxPeriodClosingCompany(c, tenantId, t,
            simplified.byCompany().getOrDefault(t.companyId(), BigDecimal.ZERO.setScale(2)))));
        return c;
    }

    TaxPeriodReopened reopen(String reason, Instant at, String by) {
        var event = new TaxPeriodReopened(event(), reason);
        status = Status.REOPENED;
        reopenedAt = at;
        reopenedBy = by;
        reopenReason = reason;
        return event;
    }

    TaxPeriodClosed event() {
        var b = balance();
        return new TaxPeriodClosed(id, tenantId, headCompanyId, period(), debitCbs, creditCbs, debitIbs, creditIbs,
            selectiveTax, b.payableCbs(), b.payableIbs(), b.leftCbs(), b.leftIbs(), collected,
            companies.stream().map(TaxPeriodClosingCompany::share).toList());
    }

    TaxBalance balance() {
        return new TaxBalance(collected, documentCount, debitCbs, creditCbs, carriedCbs, debitIbs, creditIbs, carriedIbs,
            selectiveTax);
    }

    BigDecimal simplifiedTax() {
        return companies.stream().map(TaxPeriodClosingCompany::simplifiedTax).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    UUID id() {
        return id;
    }

    YearMonth period() {
        return YearMonth.from(period);
    }

    TaxTotals.Pending pending() {
        return new TaxTotals.Pending(0, pendingCreditCbs, pendingCreditIbs);
    }

    Instant closedAt() {
        return closedAt;
    }

    TaxPeriodView.Closing view() {
        return new TaxPeriodView.Closing(id, status, closedAt, closedBy, reopenedAt, reopenedBy, reopenReason);
    }
}
