package dev.azbito.razao.fiscal.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.fiscal.Counterparty;
import dev.azbito.razao.fiscal.DocumentAmounts;
import dev.azbito.razao.fiscal.DocumentTaxes;
import dev.azbito.razao.fiscal.OperationType;
import dev.azbito.razao.fiscal.PurchaseCreditChanged;
import dev.azbito.razao.fiscal.TaxDocumentCancelled;
import dev.azbito.razao.fiscal.TaxDocumentRegistered;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResult;
import dev.azbito.razao.platform.errors.ApplicationException;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Documento fiscal. Valores e datas não mudam depois de gravados (o banco recusa); só o
 * cancelamento e a confirmação do crédito da compra.
 */
@Entity
@Table(name = "tax_document")
class TaxDocument {

    enum Source { MANUAL, IMPORTED, ISSUED }

    enum Status { ACTIVE, CANCELLED }

    /**
     * Crédito de CBS e IBS da compra. Nasce {@code PENDING} porque só vale depois que o tributo da
     * operação foi pago (LC 214/2025, art. 47); {@code NONE} quando a compra não dá crédito.
     */
    enum CreditStatus { NONE, PENDING, CONFIRMED }

    enum CreditSource { MANUAL, TAX_AUTHORITY }

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "company_id", nullable = false, updatable = false)
    private UUID companyId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private OperationType type;

    @Column(nullable = false, updatable = false)
    private String model;

    @Column(name = "access_key", updatable = false)
    private String accessKey;

    @Column(updatable = false)
    private String series;

    @Column(nullable = false, updatable = false)
    private String number;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private OffsetDateTime issuedAt;

    @Column(nullable = false, updatable = false)
    private LocalDate period;

    @Column(name = "posted_on", nullable = false, updatable = false)
    private LocalDate postedOn;

    @Column(name = "counterparty_tax_id", updatable = false)
    private String counterpartyTaxId;

    @Column(name = "counterparty_name", updatable = false)
    private String counterpartyName;

    @Column(name = "operation_amount", nullable = false, updatable = false)
    private BigDecimal operationAmount;

    @Column(name = "document_total", nullable = false, updatable = false)
    private BigDecimal documentTotal;

    @Column(nullable = false, updatable = false)
    private BigDecimal cbs;

    @Column(name = "ibs_state", nullable = false, updatable = false)
    private BigDecimal ibsState;

    @Column(name = "ibs_city", nullable = false, updatable = false)
    private BigDecimal ibsCity;

    @Column(name = "selective_tax", nullable = false, updatable = false)
    private BigDecimal selectiveTax;

    @Column(nullable = false, updatable = false)
    private BigDecimal icms;

    @Column(nullable = false, updatable = false)
    private BigDecimal pis;

    @Column(nullable = false, updatable = false)
    private BigDecimal cofins;

    @Column(nullable = false, updatable = false)
    private BigDecimal ipi;

    @Column(name = "icms_st", nullable = false, updatable = false)
    private BigDecimal icmsSt;

    @Column(nullable = false, updatable = false)
    private BigDecimal iss;

    @Column(name = "iss_withheld", nullable = false, updatable = false)
    private BigDecimal issWithheld;

    @Column(name = "federal_withheld", nullable = false, updatable = false)
    private BigDecimal federalWithheld;

    @Column(name = "taxes_due", nullable = false, updatable = false)
    private boolean taxesDue;

    @Column(name = "simulated_calculation", nullable = false, updatable = false)
    private boolean simulatedCalculation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Source source;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.ACTIVE;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancel_reason")
    private String cancelReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "credit_status", nullable = false)
    private CreditStatus creditStatus = CreditStatus.NONE;

    @Column(name = "credit_period")
    private LocalDate creditPeriod;

    @Column(name = "credit_confirmation_id")
    private UUID creditConfirmationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "credit_source")
    private CreditSource creditSource;

    @Column(name = "credited_cbs", nullable = false)
    private BigDecimal creditedCbs = BigDecimal.ZERO.setScale(2);

    @Column(name = "credited_ibs", nullable = false)
    private BigDecimal creditedIbs = BigDecimal.ZERO.setScale(2);

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "document", cascade = CascadeType.PERSIST)
    @OrderBy("number")
    private List<TaxDocumentItem> items = new ArrayList<>();

    @Version
    private Long version;

    protected TaxDocument() {
    }

    /**
     * Dados que o pedido não traz.
     *
     * @param period      mês da apuração: o da emissão ou, na compra atrasada, o primeiro aberto
     * @param givesCredit a empresa e a compra dão direito a crédito
     * @param simplifiedSale venda de empresa do Simples: o tributo sai na guia única, pela atividade do item
     */
    record Registration(UUID id, UUID tenantId, UUID companyId, Source source, YearMonth period, Counterparty counterparty,
                        DocumentAmounts amounts, boolean taxesDue, boolean givesCredit, boolean simplifiedSale) {
    }

    static TaxDocument register(Registration r, NewTaxDocument request, CalculationResult calculation) {
        var doc = new TaxDocument();
        doc.id = r.id();
        doc.tenantId = r.tenantId();
        doc.companyId = r.companyId();
        doc.type = request.type();
        doc.model = request.model();
        doc.accessKey = request.accessKey();
        doc.series = request.series();
        doc.number = request.number();
        doc.issuedAt = request.issuedAt();
        doc.period = r.period().atDay(1);
        LocalDate taxDate = request.taxDate();
        doc.postedOn = YearMonth.from(taxDate).equals(r.period()) ? taxDate : r.period().atDay(1);
        doc.counterpartyTaxId = r.counterparty().taxId();
        doc.counterpartyName = r.counterparty().name();
        doc.source = r.source();
        doc.simulatedCalculation = calculation.simulated();
        doc.createdAt = Instant.now();

        var totals = calculation.totals();
        doc.operationAmount = totals.operationAmount();
        doc.cbs = totals.cbs();
        doc.ibsState = totals.ibsState();
        doc.ibsCity = totals.ibsCity();
        doc.selectiveTax = totals.selectiveTax();

        var a = r.amounts();
        doc.documentTotal = a.total();
        doc.icms = a.icms();
        doc.pis = a.pis();
        doc.cofins = a.cofins();
        doc.ipi = a.ipi();
        doc.icmsSt = a.icmsSt();
        doc.iss = a.iss();
        doc.issWithheld = a.issWithheld();
        doc.federalWithheld = a.federalWithheld();
        doc.taxesDue = r.taxesDue();
        if (r.givesCredit() && r.taxesDue() && totals.cbs().add(totals.ibs()).signum() > 0) {
            doc.creditStatus = CreditStatus.PENDING;
        }

        for (int i = 0; i < request.items().size(); i++) {
            int number = i + 1;
            var calculated = calculation.item(number)
                .orElseThrow(() -> new ApplicationException(ErrorCode.FIS_006, number));
            doc.items.add(new TaxDocumentItem(doc, r.tenantId(), request.items().get(i), number, calculated,
                r.simplifiedSale() ? request.items().get(i).simplifiedActivity() : null));
        }
        return doc;
    }

    void cancel(String reason, Instant at) {
        if (status == Status.CANCELLED) {
            throw new BusinessRuleException(ErrorCode.FIS_013, number);
        }
        status = Status.CANCELLED;
        cancelledAt = at;
        cancelReason = reason;
    }

    /** Valores nulos confirmam o crédito inteiro; a Receita pode reconhecer menos do que a nota destaca. */
    void confirmCredit(YearMonth period, CreditSource from, BigDecimal cbsAmount, BigDecimal ibsAmount) {
        if (status == Status.CANCELLED || creditStatus != CreditStatus.PENDING) {
            throw new BusinessRuleException(ErrorCode.FIS_015, number);
        }
        if (period.isBefore(period())) {
            throw new BusinessRuleException(ErrorCode.FIS_016, number, period.toString(), period().toString());
        }
        creditStatus = CreditStatus.CONFIRMED;
        creditPeriod = period.atDay(1);
        creditSource = from;
        creditConfirmationId = UUID.randomUUID();
        creditedCbs = cbsAmount == null ? cbs : cbsAmount;
        creditedIbs = ibsAmount == null ? ibs() : ibsAmount;
    }

    /** @return o evento da confirmação desfeita, para a contabilidade estornar */
    PurchaseCreditChanged undoCredit(LocalDate on) {
        if (status == Status.CANCELLED || creditStatus != CreditStatus.CONFIRMED) {
            throw new BusinessRuleException(ErrorCode.FIS_015, number);
        }
        var event = creditEvent(on, false);
        creditStatus = CreditStatus.PENDING;
        creditPeriod = null;
        creditSource = null;
        creditConfirmationId = null;
        creditedCbs = BigDecimal.ZERO.setScale(2);
        creditedIbs = BigDecimal.ZERO.setScale(2);
        return event;
    }

    PurchaseCreditChanged creditEvent(LocalDate on, boolean confirmed) {
        return new PurchaseCreditChanged(id, creditConfirmationId, tenantId, companyId, number, on, creditedCbs, creditedIbs, confirmed);
    }

    TaxDocumentCancelled cancelledEvent() {
        // Crédito confirmado com valor zero não gerou lançamento: nada a estornar.
        boolean creditPosted = creditedCbs.add(creditedIbs).signum() > 0;
        return new TaxDocumentCancelled(id, tenantId, companyId, number, cancelReason, creditPosted ? creditConfirmationId : null);
    }

    TaxDocumentRegistered registeredEvent() {
        return new TaxDocumentRegistered(id, tenantId, companyId, type, number,
            issuedAt.toLocalDate(), period(), totals(), simulatedCalculation, postedOn, amounts(),
            counterparty(), taxesDue, creditStatus == CreditStatus.PENDING,
            items.stream().allMatch(TaxDocumentItem::service));
    }

    UUID id() {
        return id;
    }

    UUID companyId() {
        return companyId;
    }

    String number() {
        return number;
    }

    Source source() {
        return source;
    }

    Status status() {
        return status;
    }

    YearMonth period() {
        return YearMonth.from(period);
    }

    YearMonth creditPeriod() {
        return creditPeriod == null ? null : YearMonth.from(creditPeriod);
    }

    private BigDecimal ibs() {
        return ibsState.add(ibsCity);
    }

    /** IBS na mesma proporção em que a CBS foi liberada, nunca mais do que a nota destaca. */
    BigDecimal ibsFor(BigDecimal releasedCbs) {
        return cbs.signum() == 0 || releasedCbs.compareTo(cbs) >= 0 ? ibs()
            : ibs().multiply(releasedCbs).divide(cbs, 2, RoundingMode.HALF_UP);
    }

    private Counterparty counterparty() {
        return new Counterparty(counterpartyTaxId, counterpartyName);
    }

    private DocumentAmounts amounts() {
        return new DocumentAmounts(documentTotal, icms, pis, cofins, ipi, icmsSt, iss, issWithheld, federalWithheld);
    }

    DocumentTaxes totals() {
        return new DocumentTaxes(operationAmount, cbs, ibsState, ibsCity, selectiveTax);
    }

    TaxDocumentView view(boolean withItems) {
        var t = totals();
        return new TaxDocumentView(id, companyId, type, model, accessKey, number, issuedAt, period(),
            t.operationAmount(), t.cbs(), t.ibsState(), t.ibsCity(), t.selectiveTax(), documentTotal, simulatedCalculation,
            withItems ? items.stream().map(TaxDocumentItem::view).toList() : null,
            series, source, status, counterpartyTaxId == null && counterpartyName == null ? null : counterparty(),
            icms, pis, cofins, ipi, icmsSt, iss, issWithheld, federalWithheld, amounts().payable(), postedOn, taxesDue,
            new TaxDocumentView.Credit(creditStatus, creditPeriod(), creditSource, creditedCbs, creditedIbs),
            cancelledAt, cancelReason);
    }
}
