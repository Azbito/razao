package dev.azbito.razao.invoicing.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.fiscal.AccessKey;
import dev.azbito.razao.fiscal.DocumentTaxes;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway;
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
 * NF-e emitida aqui. Nasce {@code PENDING}, já numerada e assinada, antes de ir à SEFAZ: se a resposta
 * se perder, a nota está guardada e dá para perguntar por ela. O banco recusa mudar o conteúdo.
 */
@Entity
@Table(name = "invoice")
class Invoice {

    enum Status {
        /** Enviada, ou por enviar, sem resposta da SEFAZ ainda. */
        PENDING,
        AUTHORIZED,
        /** Recusada: sem valor, e o número volta a ficar livre. */
        REJECTED,
        /** Cancelamento pedido, sem resposta da SEFAZ ainda. */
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
    @Column(updatable = false)
    private int series;
    @Column(updatable = false)
    private int number;
    @Column(name = "access_key", updatable = false)
    private String accessKey;
    @Column(name = "issued_at", updatable = false)
    private OffsetDateTime issuedAt;
    @Column(updatable = false)
    private LocalDate period;
    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private Environment environment;
    @Enumerated(EnumType.STRING)
    private Status status;
    @Column(name = "recipient_tax_id", updatable = false)
    private String recipientTaxId;
    @Column(name = "recipient_name", updatable = false)
    private String recipientName;
    @Column(name = "total_amount", updatable = false)
    private BigDecimal totalAmount;
    @Column(updatable = false)
    private BigDecimal cbs;
    @Column(updatable = false)
    private BigDecimal ibs;
    private String protocol;
    @Column(name = "authorized_at")
    private OffsetDateTime authorizedAt;
    @Column(name = "status_code")
    private String statusCode;
    @Column(name = "status_reason")
    private String statusReason;
    @Column(name = "cancelled_at")
    private OffsetDateTime cancelledAt;
    /** NF-e assinada enquanto aguarda; depois de autorizada, o {@code nfeProc}. */
    @Basic(fetch = FetchType.LAZY)
    private String xml;
    @Basic(fetch = FetchType.LAZY)
    @Column(name = "pending_payload")
    private String pendingPayload;
    @Version
    private Long version;

    protected Invoice() {
    }

    /**
     * @param signedXml      NF-e assinada, exatamente como vai para a SEFAZ
     * @param pendingPayload o que o módulo fiscal precisa para registrar a venda; nulo em homologação
     */
    static Invoice pending(UUID tenantId, UUID companyId, UUID profileId, PreparedInvoice invoice, DocumentTaxes taxes,
                              String signedXml, String pendingPayload) {
        var n = new Invoice();
        n.id = UUID.randomUUID();
        n.tenantId = tenantId;
        n.companyId = companyId;
        n.profileId = profileId;
        n.series = invoice.series();
        n.number = invoice.number();
        n.accessKey = invoice.key().value();
        n.issuedAt = invoice.issuedAt();
        n.period = YearMonth.from(invoice.issuedAt()).atDay(1);
        n.environment = invoice.environment();
        n.status = Status.PENDING;
        var d = invoice.recipient();
        n.recipientTaxId = d.taxId() != null ? d.taxId() : d.personTaxId();
        n.recipientName = d.name();
        n.totalAmount = invoice.payable();
        n.cbs = invoice.taxLayout().cbsIbs ? taxes.cbs() : BigDecimal.ZERO;
        n.ibs = invoice.taxLayout().cbsIbs ? taxes.ibs() : BigDecimal.ZERO;
        n.xml = signedXml;
        n.pendingPayload = pendingPayload;
        return n;
    }

    /** @param documentId venda registrada no fiscal; nula em homologação, que não tem valor */
    void authorize(SefazGateway.Reply reply, UUID documentId, String authorizedXml) {
        status = Status.AUTHORIZED;
        taxDocumentId = documentId;
        protocol = reply.protocol();
        authorizedAt = reply.at();
        statusCode = reply.code();
        statusReason = cut(reply.reason());
        xml = authorizedXml;
        pendingPayload = null;
    }

    void reject(SefazGateway.Reply reply) {
        status = Status.REJECTED;
        statusCode = reply.code();
        statusReason = cut(reply.reason());
        pendingPayload = null;
    }

    void requestCancellation() {
        status = Status.CANCELLING;
    }

    void cancellationRefused() {
        status = Status.AUTHORIZED;
    }

    void cancel(OffsetDateTime at) {
        status = Status.CANCELLED;
        cancelledAt = at;
    }

    static String cut(String reason) {
        return reason == null || reason.length() <= 500 ? reason : reason.substring(0, 500);
    }

    UUID id() {
        return id;
    }

    UUID tenantId() {
        return tenantId;
    }

    UUID companyId() {
        return companyId;
    }

    UUID taxDocumentId() {
        return taxDocumentId;
    }

    Status status() {
        return status;
    }

    Environment environment() {
        return environment;
    }

    int number() {
        return number;
    }

    String protocol() {
        return protocol;
    }

    String xml() {
        return xml;
    }

    String pendingPayload() {
        return pendingPayload;
    }

    AccessKey key() {
        return new AccessKey(accessKey);
    }

    InvoiceView view(List<InvoiceEvent.View> events) {
        return new InvoiceView(id, companyId, profileId, taxDocumentId, series, number, accessKey, issuedAt,
            YearMonth.from(period), environment, status, new InvoiceView.Recipient(recipientTaxId, recipientName),
            totalAmount, cbs, ibs, protocol, authorizedAt, statusCode, statusReason, cancelledAt, events);
    }

    /**
     * @param taxDocumentId o mesmo documento em {@code /api/documents/{id}}, com os tributos por item
     * @param statusCode        código da resposta da SEFAZ (100 autorizada; os outros são o motivo da recusa)
     * @param events            cancelamento e cartas de correção; só no detalhe
     */
    record InvoiceView(
        UUID id,
        UUID companyId,
        UUID profileId,
        @Nullable UUID taxDocumentId,
        int series,
        int number,
        String accessKey,
        OffsetDateTime issuedAt,
        YearMonth period,
        Environment environment,
        Status status,
        Recipient recipient,
        BigDecimal totalAmount,
        BigDecimal cbs,
        BigDecimal ibs,
        @Nullable String protocol,
        @Nullable OffsetDateTime authorizedAt,
        @Nullable String statusCode,
        @Nullable String statusReason,
        @Nullable OffsetDateTime cancelledAt,
        @Nullable List<InvoiceEvent.View> events) {

        record Recipient(String taxId, String name) {
        }
    }
}
