package dev.azbito.razao.invoicing.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.UUID;

import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.invoicing.internal.nfse.IssuedServiceInvoice;
import dev.azbito.razao.invoicing.internal.nfse.ServiceDeclaration;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.jspecify.annotations.Nullable;

/**
 * NFS-e emitida aqui. Nasce {@code PENDING}, com a declaração já numerada e assinada, antes de ir ao sistema
 * nacional: se a resposta se perder, dá para perguntar pela declaração. O banco recusa mudar o conteúdo.
 */
@Entity
@Table(name = "service_invoice")
class ServiceInvoice {

    enum Status {
        /** Enviada, ou por enviar, sem resposta ainda. */
        PENDING,
        AUTHORIZED,
        /** Recusada: não existe como nota. */
        REJECTED,
        /** Cancelamento pedido, sem resposta ainda. */
        CANCELLING,
        CANCELLED
    }

    @Id
    private UUID id;

    @Column(name = "tenant_id", updatable = false)
    private UUID tenantId;

    @Column(name = "company_id", updatable = false)
    private UUID companyId;

    @Column(name = "tax_document_id")
    private UUID taxDocumentId;

    @Column(name = "profile_id", updatable = false)
    private UUID profileId;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private Environment environment;

    @Enumerated(EnumType.STRING)
    private Status status;

    @Column(updatable = false)
    private int series;

    @Column(name = "declaration_number", updatable = false)
    private long declarationNumber;

    @Column(name = "declaration_id", updatable = false)
    private String declarationId;

    private String number;

    @Column(name = "access_key")
    private String accessKey;

    @Column(name = "issued_at", updatable = false)
    private OffsetDateTime issuedAt;

    @Column(updatable = false)
    private LocalDate competence;

    @Column(updatable = false)
    private LocalDate period;

    @Column(name = "customer_tax_id", updatable = false)
    private String customerTaxId;

    @Column(name = "customer_name", updatable = false)
    private String customerName;

    @Column(name = "activity_code", updatable = false)
    private String activityCode;

    @Column(updatable = false)
    private String description;

    @Column(updatable = false)
    private BigDecimal amount;

    /** ISS pela alíquota do cadastro do serviço, antes de o sistema nacional responder. */
    @Column(name = "expected_iss", updatable = false)
    private BigDecimal expectedIss;
    private BigDecimal iss;
    private BigDecimal withheld;
    private BigDecimal cbs;
    private BigDecimal ibs;

    @Column(name = "net_amount")
    private BigDecimal netAmount;

    @Column(name = "authorized_at")
    private OffsetDateTime authorizedAt;

    @Column(name = "status_code")
    private String statusCode;

    @Column(name = "status_reason")
    private String statusReason;

    /** A declaração assinada enquanto aguarda; depois, a NFS-e. */
    @Basic(fetch = FetchType.LAZY)
    private String xml;

    @Column(name = "cancel_code")
    private String cancelCode;

    @Column(name = "cancel_reason")
    private String cancelReason;

    @Column(name = "cancel_requested_by")
    private String cancelRequestedBy;

    /** O pedido assinado enquanto aguarda; depois, o evento registrado. */
    @Basic(fetch = FetchType.LAZY)
    @Column(name = "cancel_xml")
    private String cancelXml;

    @Column(name = "cancelled_at")
    private OffsetDateTime cancelledAt;

    @Version
    private Long version;

    protected ServiceInvoice() {
    }

    /**
     * Valores da nota.
     *
     * @param withheld  retenções somadas, inclusive o ISS retido
     * @param netAmount o que o cliente paga
     */
    record Values(BigDecimal iss, BigDecimal withheld, BigDecimal cbs, BigDecimal ibs, BigDecimal netAmount) {
    }

    /** @param expected previsão dos valores; quem decide é o sistema nacional */
    static ServiceInvoice pending(UUID tenantId, UUID companyId, UUID profileId, @Nullable String activityCode,
                                  ServiceDeclaration declaration, Values expected, String signedXml) {
        var i = new ServiceInvoice();
        i.id = UUID.randomUUID();
        i.tenantId = tenantId;
        i.companyId = companyId;
        i.profileId = profileId;
        i.activityCode = activityCode;
        i.environment = declaration.environment();
        i.status = Status.PENDING;
        i.series = declaration.series();
        i.declarationNumber = declaration.number();
        i.declarationId = declaration.id();
        i.issuedAt = declaration.issuedAt();
        i.competence = declaration.competence();
        i.period = YearMonth.from(declaration.competence()).atDay(1);
        i.customerTaxId = declaration.customer().taxId();
        i.customerName = declaration.customer().name();
        i.description = declaration.service().description();
        i.amount = declaration.amounts().amount();
        i.assign(expected);
        i.expectedIss = expected.iss();
        i.xml = signedXml;
        return i;
    }

    private void assign(Values values) {
        iss = values.iss();
        withheld = values.withheld();
        cbs = values.cbs();
        ibs = values.ibs();
        netAmount = values.netAmount();
    }

    /** @param documentId venda registrada no fiscal; nula em teste, que não tem valor */
    void authorize(IssuedServiceInvoice issued, Values values, @Nullable UUID documentId, String authorizedXml) {
        status = Status.AUTHORIZED;
        number = issued.number();
        accessKey = issued.accessKey();
        authorizedAt = issued.authorizedAt();
        taxDocumentId = documentId;
        assign(values);
        xml = authorizedXml;
    }

    void reject(String code, String reason) {
        status = Status.REJECTED;
        statusCode = code;
        statusReason = Invoice.cut(reason);
    }

    void requestCancellation(String code, String reason, String actor, String signedRequest) {
        status = Status.CANCELLING;
        statusCode = null;
        statusReason = null;
        cancelCode = code;
        cancelReason = reason;
        cancelRequestedBy = actor;
        cancelXml = signedRequest;
    }

    void cancellationRefused(String code, String reason) {
        status = Status.AUTHORIZED;
        statusCode = code;
        statusReason = Invoice.cut(reason);
    }

    void cancel(OffsetDateTime at, String eventXml) {
        status = Status.CANCELLED;
        cancelledAt = at;
        cancelXml = eventXml;
    }

    UUID id() {
        return id;
    }

    UUID companyId() {
        return companyId;
    }

    @Nullable UUID taxDocumentId() {
        return taxDocumentId;
    }

    Status status() {
        return status;
    }

    Environment environment() {
        return environment;
    }

    String declarationId() {
        return declarationId;
    }

    @Nullable String number() {
        return number;
    }

    @Nullable String accessKey() {
        return accessKey;
    }

    @Nullable String activityCode() {
        return activityCode;
    }

    LocalDate competence() {
        return competence;
    }

    String xml() {
        return xml;
    }

    @Nullable String cancelReason() {
        return cancelReason;
    }

    @Nullable String cancelXml() {
        return cancelXml;
    }

    ServiceInvoiceView view() {
        return new ServiceInvoiceView(id, companyId, profileId, taxDocumentId, environment, status, series, declarationNumber, number,
            accessKey, issuedAt, competence, YearMonth.from(period), new ServiceInvoiceView.Customer(customerTaxId, customerName),
            description, amount, iss, expectedIss, withheld, cbs, ibs, netAmount, authorizedAt, statusCode, statusReason, cancelReason, cancelledAt);
    }

    /**
     * @param declarationNumber número da declaração (DPS), dado aqui
     * @param number            número da NFS-e, dado pelo sistema nacional
     * @param competence        dia em que o serviço foi prestado; é o mês dele que entra na apuração
     * @param expectedIss       ISS pela alíquota do cadastro. Diferente de {@code iss}, o município cobra outra
     * @param withheld          retenções somadas, inclusive o ISS retido
     * @param netAmount         o que o cliente paga. Até a autorização, os valores são previsão
     * @param statusReason      motivo da recusa da nota ou do cancelamento
     */
    record ServiceInvoiceView(
        UUID id,
        UUID companyId,
        UUID profileId,
        @Nullable UUID taxDocumentId,
        Environment environment,
        Status status,
        int series,
        long declarationNumber,
        @Nullable String number,
        @Nullable String accessKey,
        OffsetDateTime issuedAt,
        LocalDate competence,
        YearMonth period,
        Customer customer,
        String description,
        BigDecimal amount,
        BigDecimal iss,
        @Nullable BigDecimal expectedIss,
        BigDecimal withheld,
        BigDecimal cbs,
        BigDecimal ibs,
        BigDecimal netAmount,
        @Nullable OffsetDateTime authorizedAt,
        @Nullable String statusCode,
        @Nullable String statusReason,
        @Nullable String cancelReason,
        @Nullable OffsetDateTime cancelledAt) {

        record Customer(String taxId, String name) {
        }
    }
}
