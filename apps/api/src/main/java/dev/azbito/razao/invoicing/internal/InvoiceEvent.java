package dev.azbito.razao.invoicing.internal;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

import dev.azbito.razao.invoicing.internal.nfe.SefazGateway;
import dev.azbito.razao.invoicing.internal.nfe.SefazMessages.EventType;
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

/** Cancelamento ou carta de correção de uma NF-e. Como a nota, é gravado antes de ir à SEFAZ. */
@Entity
@Table(name = "invoice_event")
class InvoiceEvent {

    enum Kind {
        CANCELLATION(EventType.CANCELLATION), CORRECTION(EventType.CORRECTION);

        final EventType type;

        Kind(EventType type) {
            this.type = type;
        }
    }

    enum Status { PENDING, REGISTERED, REJECTED }

    @Id
    private UUID id;
    @Column(name = "tenant_id", updatable = false)
    private UUID tenantId;
    @Column(name = "company_id", updatable = false)
    private UUID companyId;
    @Column(name = "invoice_id", updatable = false)
    private UUID invoiceId;
    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private Kind kind;
    @Column(updatable = false)
    private int sequence;
    @Column(updatable = false)
    private String text;
    @Enumerated(EnumType.STRING)
    private Status status;
    private String protocol;
    @Column(name = "registered_at")
    private OffsetDateTime registeredAt;
    @Column(name = "status_code")
    private String statusCode;
    @Column(name = "status_reason")
    private String statusReason;
    /** Evento assinado enquanto aguarda; depois de registrado, o {@code procEventoNFe}. */
    @Basic(fetch = FetchType.LAZY)
    private String xml;
    @Column(name = "requested_at", updatable = false)
    private Instant requestedAt;
    @Column(name = "requested_by", updatable = false)
    private String requestedBy;
    @Version
    private Long version;

    protected InvoiceEvent() {
    }

    static InvoiceEvent request(Invoice invoice, Kind kind, int sequence, String text, String signedXml, Instant at, String by) {
        var e = new InvoiceEvent();
        e.id = UUID.randomUUID();
        e.tenantId = invoice.tenantId();
        e.companyId = invoice.companyId();
        e.invoiceId = invoice.id();
        e.kind = kind;
        e.sequence = sequence;
        e.text = text;
        e.status = Status.PENDING;
        e.xml = signedXml;
        e.requestedAt = at;
        e.requestedBy = by;
        return e;
    }

    void register(SefazGateway.Reply reply, String registeredXml) {
        status = Status.REGISTERED;
        protocol = reply.protocol();
        registeredAt = reply.at();
        statusCode = reply.code();
        statusReason = Invoice.cut(reply.reason());
        xml = registeredXml;
    }

    void reject(SefazGateway.Reply reply) {
        status = Status.REJECTED;
        statusCode = reply.code();
        statusReason = Invoice.cut(reply.reason());
    }

    UUID id() {
        return id;
    }

    UUID invoiceId() {
        return invoiceId;
    }

    Kind kind() {
        return kind;
    }

    int sequence() {
        return sequence;
    }

    String text() {
        return text;
    }

    Status status() {
        return status;
    }

    String xml() {
        return xml;
    }

    View view() {
        return new View(id, kind, sequence, text, status, protocol, registeredAt, statusCode, statusReason, requestedAt, requestedBy);
    }

    record View(UUID id, Kind kind, int sequence, String text, Status status, @Nullable String protocol, @Nullable OffsetDateTime registeredAt,
                @Nullable String statusCode, @Nullable String statusReason, Instant requestedAt, String requestedBy) {
    }
}
