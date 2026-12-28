package dev.azbito.razao.taxperiod.internal;

import java.math.BigDecimal;
import java.util.UUID;

import dev.azbito.razao.fiscal.TaxTotals;
import dev.azbito.razao.taxperiod.TaxPeriodClosed;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Parte de um estabelecimento no mês fechado. */
@Entity
@Table(name = "tax_period_closing_company")
class TaxPeriodClosingCompany {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "closing_id", nullable = false, updatable = false)
    private TaxPeriodClosing closing;

    @Column(name = "company_id", nullable = false, updatable = false)
    private UUID companyId;

    @Column(name = "debit_cbs", nullable = false, updatable = false)
    private BigDecimal debitCbs;

    @Column(name = "credit_cbs", nullable = false, updatable = false)
    private BigDecimal creditCbs;

    @Column(name = "debit_ibs", nullable = false, updatable = false)
    private BigDecimal debitIbs;

    @Column(name = "credit_ibs", nullable = false, updatable = false)
    private BigDecimal creditIbs;

    @Column(name = "selective_tax", nullable = false, updatable = false)
    private BigDecimal selectiveTax;

    @Column(name = "simplified_tax", nullable = false, updatable = false)
    private BigDecimal simplifiedTax;

    protected TaxPeriodClosingCompany() {
    }

    TaxPeriodClosingCompany(TaxPeriodClosing closing, UUID tenantId, TaxTotals.Totals totals, BigDecimal simplifiedTax) {
        this.id = UUID.randomUUID();
        this.closing = closing;
        this.tenantId = tenantId;
        this.companyId = totals.companyId();
        this.debitCbs = totals.debitCbs();
        this.creditCbs = totals.creditCbs();
        this.debitIbs = totals.debitIbs();
        this.creditIbs = totals.creditIbs();
        this.selectiveTax = totals.selectiveTax();
        this.simplifiedTax = simplifiedTax;
    }

    BigDecimal simplifiedTax() {
        return simplifiedTax;
    }

    TaxPeriodClosed.CompanyShare share() {
        return new TaxPeriodClosed.CompanyShare(id, companyId, debitCbs, creditCbs, debitIbs, creditIbs, selectiveTax, simplifiedTax);
    }
}
