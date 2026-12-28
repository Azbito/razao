package dev.azbito.razao.fiscal.internal;

import java.math.BigDecimal;
import java.util.UUID;

import dev.azbito.razao.fiscal.internal.calculator.CalculationResult.CalculatedItem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "tax_document_item")
class TaxDocumentItem {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false, updatable = false)
    private TaxDocument document;

    private int number;
    private String description;
    private String commodityCode;
    private String serviceCode;
    private String serviceListCode;
    private String taxSituation;

    @Column(name = "tax_classification")
    private String taxClassification;

    private BigDecimal quantity;
    private String unit;
    private BigDecimal amount;

    @Column(name = "tax_base")
    private BigDecimal taxBase;

    @Column(name = "cbs_rate")
    private BigDecimal cbsRate;
    private BigDecimal cbs;

    @Column(name = "ibs_state_rate")
    private BigDecimal ibsStateRate;
    @Column(name = "ibs_state")
    private BigDecimal ibsState;

    @Column(name = "ibs_city_rate")
    private BigDecimal ibsCityRate;
    @Column(name = "ibs_city")
    private BigDecimal ibsCity;

    @Column(name = "selective_tax")
    private BigDecimal selectiveTax;

    @Column(name = "calculation_note")
    private String calculationNote;
    @Column(name = "activity_code")
    private String activityCode;

    protected TaxDocumentItem() {
    }

    /** @param activityCode nula quando quem vende não é do Simples */
    TaxDocumentItem(TaxDocument document, UUID tenantId, NewTaxDocument.Item request, int number, CalculatedItem calculated,
                  String activityCode) {
        this.id = UUID.randomUUID();
        this.document = document;
        this.tenantId = tenantId;
        this.number = number;
        this.description = request.description();
        this.commodityCode = request.commodityCode();
        this.serviceCode = request.serviceCode();
        this.serviceListCode = request.serviceListCode();
        this.taxSituation = request.taxSituation();
        this.taxClassification = request.taxClassification();
        this.quantity = request.quantity();
        this.unit = request.unit();
        this.amount = request.amount();
        this.taxBase = calculated.taxBase();
        this.cbsRate = calculated.cbsRate();
        this.cbs = calculated.cbs();
        this.ibsStateRate = calculated.ibsStateRate();
        this.ibsState = calculated.ibsState();
        this.ibsCityRate = calculated.ibsCityRate();
        this.ibsCity = calculated.ibsCity();
        this.selectiveTax = calculated.selectiveTax();
        this.calculationNote = calculated.calculationNote();
        this.activityCode = activityCode;
    }

    boolean service() {
        return commodityCode == null;
    }

    TaxDocumentView.ItemView view() {
        return new TaxDocumentView.ItemView(number, description, commodityCode, serviceCode, serviceListCode, taxSituation, taxClassification, quantity, unit, amount,
            taxBase, cbsRate, cbs, ibsStateRate, ibsState, ibsCityRate, ibsCity,
            selectiveTax, calculationNote, activityCode);
    }
}
