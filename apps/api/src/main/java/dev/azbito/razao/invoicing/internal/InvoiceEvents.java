package dev.azbito.razao.invoicing.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.fiscal.TaxDocumentService;
import dev.azbito.razao.invoicing.internal.InvoiceEvent.Kind;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway.Caller;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway.Outcome;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway.Reply;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway.SefazUnavailableException;
import dev.azbito.razao.invoicing.internal.nfe.SefazMessages;
import dev.azbito.razao.invoicing.internal.nfe.Xml;
import dev.azbito.razao.invoicing.internal.nfe.XmlSigner;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;
import dev.azbito.razao.platform.jobs.WorkHandler;
import dev.azbito.razao.platform.jobs.WorkQueue;
import dev.azbito.razao.platform.jobs.WorkRunner;
import dev.azbito.razao.platform.tenancy.TenantContext;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Cancelamento e carta de correção. Seguem o mesmo caminho da emissão: grava, manda fora da transação,
 * aplica a resposta. O cancelamento só mexe na apuração e no razão depois que a SEFAZ confirma.
 */
@Component
class InvoiceEvents implements WorkHandler {

    static final String KIND = "INVOICE_EVENT";
    private static final int MAX_CORRECTIONS = 20;
    private static final Logger log = LoggerFactory.getLogger(InvoiceEvents.class);

    private final InvoiceRepository invoices;
    private final InvoiceEventRepository events;
    private final CompanyDirectory companies;
    private final CertificateService certificates;
    private final SefazGateway sefaz;
    private final XmlSigner signer;
    private final TaxDocumentService fiscal;
    private final WorkQueue queue;
    private final TransactionTemplate transaction;
    private final Clock clock;

    InvoiceEvents(InvoiceRepository invoices, InvoiceEventRepository events, CompanyDirectory companies,
                  CertificateService certificates, SefazGateway sefaz, XmlSigner signer, TaxDocumentService fiscal,
                  WorkQueue queue, TransactionTemplate transaction, Clock clock) {
        this.invoices = invoices;
        this.events = events;
        this.companies = companies;
        this.certificates = certificates;
        this.sefaz = sefaz;
        this.signer = signer;
        this.fiscal = fiscal;
        this.queue = queue;
        this.transaction = transaction;
        this.clock = clock;
    }

    Invoice.InvoiceView cancel(UUID invoiceId, String reason) {
        return send(request(invoiceId, Kind.CANCELLATION, reason));
    }

    /** A última carta substitui as anteriores: o texto precisa trazer todas as correções. */
    Invoice.InvoiceView correct(UUID invoiceId, String text) {
        return send(request(invoiceId, Kind.CORRECTION, text));
    }

    private UUID request(UUID invoiceId, Kind kind, String text) {
        return transaction.execute(_ -> {
            var invoice = invoices.findForUpdate(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMI_005, invoiceId));
            var previous = events.findByInvoiceIdOrderByRequestedAtAsc(invoiceId);
            if (invoice.status() != Invoice.Status.AUTHORIZED
                || previous.stream().anyMatch(e -> e.status() == InvoiceEvent.Status.PENDING)) {
                throw new BusinessRuleException(ErrorCode.EMI_012, invoice.number());
            }
            int sequence = 1;
            if (kind == Kind.CORRECTION) {
                sequence += (int) previous.stream()
                    .filter(e -> e.kind() == Kind.CORRECTION && e.status() == InvoiceEvent.Status.REGISTERED).count();
                if (sequence > MAX_CORRECTIONS) {
                    throw new BusinessRuleException(ErrorCode.EMI_021, invoice.number(), MAX_CORRECTIONS);
                }
            } else {
                if (invoice.taxDocumentId() != null) {
                    fiscal.requireCancellable(invoice.taxDocumentId());
                }
                invoice.requestCancellation();
            }
            var company = companies.require(invoice.companyId());
            var doc = SefazMessages.event(new SefazMessages.Event(kind.type, sequence, invoice.key(), company.taxId(),
                invoice.environment(), OffsetDateTime.now(clock.withZone(InvoiceIssuing.ZONE)).truncatedTo(ChronoUnit.SECONDS),
                invoice.protocol(), text));
            signer.sign(doc, "infEvento", certificates.require(company));
            var event = events.save(InvoiceEvent.request(invoice, kind, sequence, text, Xml.write(doc), clock.instant(),
                TenantContext.actor().name()));
            queue.schedule(KIND, event.id(), InvoiceDelivery.FIRST_CHECK);
            return event.id();
        });
    }

    private Invoice.InvoiceView send(UUID eventId) {
        var delivery = load(eventId);
        try {
            Reply reply = sefaz.sendEvent(delivery.caller(), delivery.xml());
            if (reply.outcome() == Outcome.ASK_AGAIN) {
                reply = registered(delivery).orElse(reply);
            }
            if (reply.outcome() != Outcome.ASK_AGAIN) {
                settle(eventId, reply);
                if (reply.outcome() == Outcome.REJECTED) {
                    throw new BusinessRuleException(ErrorCode.EMI_013,
                        List.of(Map.of("status", reply.code(), "reason", String.valueOf(reply.reason()))), reply.code(), reply.reason());
                }
            }
        } catch (SefazUnavailableException e) {
            log.warn("Evento {} da NF-e {} sem resposta da SEFAZ: {}", delivery.event().kind(), delivery.invoice().key(), e.getMessage());
        }
        return view(delivery.invoice().id());
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public Optional<Duration> run(UUID eventId, int attempt) {
        var delivery = load(eventId);
        if (delivery.event().status() != InvoiceEvent.Status.PENDING) {
            return Optional.empty();
        }
        Reply reply = registered(delivery).orElseGet(() -> sefaz.sendEvent(delivery.caller(), delivery.xml()));
        if (reply.outcome() == Outcome.ASK_AGAIN) {
            return Optional.of(WorkRunner.backoff(attempt));
        }
        settle(eventId, reply);
        return Optional.empty();
    }

    /** A SEFAZ já registrou este evento? */
    private Optional<Reply> registered(Delivery delivery) {
        var event = delivery.event();
        return sefaz.query(delivery.caller(), delivery.invoice().key()).events().stream()
            .filter(e -> e.type().equals(event.kind().type.code) && e.sequence() == event.sequence())
            .map(SefazGateway.RegisteredEvent::reply)
            .findFirst();
    }

    private void settle(UUID eventId, Reply reply) {
        transaction.executeWithoutResult(_ -> {
            // Sempre a nota primeiro: a mesma ordem de quem pede o evento, para um não esperar o outro para sempre.
            var invoice = invoices.findForUpdate(events.findById(eventId).orElseThrow().invoiceId()).orElseThrow();
            var event = events.findById(eventId).orElseThrow();
            if (event.status() != InvoiceEvent.Status.PENDING) {
                return;
            }
            boolean cancellation = event.kind() == Kind.CANCELLATION;
            if (reply.outcome() == Outcome.ACCEPTED) {
                event.register(reply, SefazMessages.registeredEvent(event.xml(), reply.xml()));
                if (cancellation) {
                    invoice.cancel(reply.at());
                    if (invoice.taxDocumentId() != null) {
                        fiscal.cancelIssued(invoice.taxDocumentId(), event.text());
                    }
                }
            } else {
                event.reject(reply);
                if (cancellation) {
                    invoice.cancellationRefused();
                }
            }
            queue.done(KIND, eventId);
            log.info("Evento {} da NF-e {}: {} {}", event.kind(), invoice.key(), reply.code(), reply.reason());
        });
    }

    private Delivery load(UUID eventId) {
        return transaction.execute(_ -> {
            var event = events.findById(eventId).orElseThrow();
            var invoice = invoices.findById(event.invoiceId()).orElseThrow();
            var company = companies.require(invoice.companyId());
            return new Delivery(event, invoice, event.xml(),
                new Caller(company.state(), invoice.environment(), certificates.require(company)));
        });
    }

    Invoice.InvoiceView view(UUID invoiceId) {
        return transaction.execute(_ -> invoices.findById(invoiceId)
            .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMI_005, invoiceId))
            .view(events.findByInvoiceIdOrderByRequestedAtAsc(invoiceId).stream().map(InvoiceEvent::view).toList()));
    }

    /** O {@code procEventoNFe}, que também se guarda e se envia ao cliente. */
    InvoiceIssuing.AuthorizedXml xml(UUID invoiceId, UUID eventId) {
        return transaction.execute(_ -> {
            var event = events.findById(eventId)
                .filter(e -> e.invoiceId().equals(invoiceId) && e.status() == InvoiceEvent.Status.REGISTERED)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMI_005, eventId));
            var invoice = invoices.findById(invoiceId).orElseThrow();
            return new InvoiceIssuing.AuthorizedXml("%s-%s-%d-procEventoNFe.xml".formatted(invoice.key().value(),
                event.kind().type.code, event.sequence()), event.xml());
        });
    }

    private record Delivery(InvoiceEvent event, Invoice invoice, String xml, Caller caller) {
    }
}
