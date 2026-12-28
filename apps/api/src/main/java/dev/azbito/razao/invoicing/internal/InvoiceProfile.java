package dev.azbito.razao.invoicing.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "invoice_profile")
class InvoiceProfile {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    private String name;
    private boolean officeDefault;
    @Column(name = "operation_description")
    private String operationDescription;
    @Column(name = "in_state_operation_code")
    private String inStateOperationCode;
    @Column(name = "interstate_operation_code")
    private String interstateOperationCode;
    private int purpose;
    @Column(name = "final_consumer")
    private boolean finalConsumer;
    private int buyerPresence;
    @Column(name = "freight_mode")
    private int freightMode;
    @Column(name = "payment_method")
    private String paymentMethod;
    @Column(name = "default_unit")
    private String defaultUnit;
    @Column(name = "goods_origin")
    private int goodsOrigin;
    @Column(name = "icms_situation")
    private String icmsSituation;
    @Column(name = "icms_in_state_rate")
    private BigDecimal icmsInStateRate;
    @Column(name = "icms_interstate_rate")
    private BigDecimal icmsInterstateRate;
    @Column(name = "pis_situation")
    private String pisSituation;
    @Column(name = "pis_rate")
    private BigDecimal pisRate;
    @Column(name = "cofins_situation")
    private String cofinsSituation;
    @Column(name = "cofins_rate")
    private BigDecimal cofinsRate;
    @Column(name = "ibs_cbs_situation")
    private String ibsCbsSituation;
    @Column(name = "tax_classification")
    private String taxClassification;
    @Column(name = "additional_information")
    private String additionalInformation;
    @Column(name = "icms_base_reduction")
    private BigDecimal icmsBaseReduction;
    @Column(name = "icms_benefit_code")
    private String icmsBenefitCode;
    @Column(name = "simplified_credit_rate")
    private BigDecimal simplifiedCreditRate;
    @Column(name = "activity_code")
    private String activityCode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    private Long version;

    protected InvoiceProfile() {
    }

    static InvoiceProfile create(UUID tenantId, InvoiceProfileData data) {
        var p = new InvoiceProfile();
        p.id = UUID.randomUUID();
        p.tenantId = tenantId;
        p.createdAt = Instant.now();
        p.update(data);
        return p;
    }

    void update(InvoiceProfileData d) {
        name = d.name().strip();
        officeDefault = d.officeDefault();
        operationDescription = d.operationDescription().strip();
        inStateOperationCode = d.inStateOperationCode();
        interstateOperationCode = d.interstateOperationCode();
        purpose = d.purpose();
        finalConsumer = d.finalConsumer();
        buyerPresence = Integer.parseInt(d.buyerPresence());
        freightMode = Integer.parseInt(d.freightMode());
        paymentMethod = d.paymentMethod();
        defaultUnit = d.defaultUnit();
        goodsOrigin = d.goodsOrigin();
        icmsSituation = d.icms().taxSituation();
        boolean icmsTaxed = d.icms().taxed();
        icmsBaseReduction = "20".equals(icmsSituation) ? d.icms().baseReduction() : null;
        icmsBenefitCode = d.icms().benefitCode();
        simplifiedCreditRate = "101".equals(icmsSituation) ? d.icms().creditRate() : null;
        activityCode = d.activityCode();
        icmsInStateRate = icmsTaxed ? d.icms().inStateRate() : null;
        icmsInterstateRate = icmsTaxed ? d.icms().interstateRate() : null;
        pisSituation = d.pis().taxSituation();
        pisRate = taxed(pisSituation) ? d.pis().rate() : null;
        cofinsSituation = d.cofins().taxSituation();
        cofinsRate = taxed(cofinsSituation) ? d.cofins().rate() : null;
        ibsCbsSituation = d.ibsCbs().taxSituation();
        taxClassification = d.ibsCbs().taxClassification();
        additionalInformation = d.additionalInformation();
    }

    private static boolean taxed(String taxSituation) {
        return "01".equals(taxSituation) || "02".equals(taxSituation);
    }

    UUID id() {
        return id;
    }

    String name() {
        return name;
    }

    boolean officeDefault() {
        return officeDefault;
    }

    String operationDescription() {
        return operationDescription;
    }

    String operationCode(boolean interstate) {
        return interstate ? interstateOperationCode : inStateOperationCode;
    }

    int purpose() {
        return purpose;
    }

    boolean finalConsumer() {
        return finalConsumer;
    }

    int buyerPresence() {
        return buyerPresence;
    }

    int freightMode() {
        return freightMode;
    }

    String paymentMethod() {
        return paymentMethod;
    }

    String defaultUnit() {
        return defaultUnit;
    }

    int goodsOrigin() {
        return goodsOrigin;
    }

    String icmsSituation() {
        return icmsSituation;
    }

    BigDecimal icmsInStateRate() {
        return icmsInStateRate;
    }

    /** Nula quando vale a regra nacional. */
    BigDecimal icmsInterstateRate() {
        return icmsInterstateRate;
    }

    BigDecimal icmsBaseReduction() {
        return icmsBaseReduction;
    }

    String icmsBenefitCode() {
        return icmsBenefitCode;
    }

    BigDecimal simplifiedCreditRate() {
        return simplifiedCreditRate;
    }

    /** O CSOSN tem 3 dígitos; o CST, 2. Um não serve na nota do outro regime. */
    boolean simplified() {
        return icmsSituation.length() == 3;
    }

    String activityCode() {
        return activityCode;
    }

    String pisSituation() {
        return pisSituation;
    }

    BigDecimal pisRate() {
        return pisRate;
    }

    String cofinsSituation() {
        return cofinsSituation;
    }

    BigDecimal cofinsRate() {
        return cofinsRate;
    }

    String ibsCbsSituation() {
        return ibsCbsSituation;
    }

    String taxClassification() {
        return taxClassification;
    }

    String additionalInformation() {
        return additionalInformation;
    }

    ProfileView view() {
        return new ProfileView(id, new InvoiceProfileData(name, officeDefault, operationDescription, inStateOperationCode, interstateOperationCode,
            purpose, finalConsumer, String.valueOf(buyerPresence), String.valueOf(freightMode), paymentMethod,
            defaultUnit, goodsOrigin,
            new InvoiceProfileData.Icms(icmsSituation, icmsInStateRate, icmsInterstateRate, icmsBaseReduction, icmsBenefitCode,
                simplifiedCreditRate),
            new InvoiceProfileData.Contribution(pisSituation, pisRate),
            new InvoiceProfileData.Contribution(cofinsSituation, cofinsRate),
            new InvoiceProfileData.IbsCbs(ibsCbsSituation, taxClassification),
            additionalInformation, activityCode));
    }

    /** {@code @JsonUnwrapped}: o JSON de saída é o mesmo da entrada, mais o {@code id}. */
    record ProfileView(UUID id, @com.fasterxml.jackson.annotation.JsonUnwrapped InvoiceProfileData profile) {
    }
}
