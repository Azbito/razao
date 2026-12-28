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
import dev.azbito.razao.invoicing.internal.ServiceInvoice.Status;
import dev.azbito.razao.invoicing.internal.nfe.NfeText;
import dev.azbito.razao.invoicing.internal.nfe.Xml;
import dev.azbito.razao.invoicing.internal.nfe.XmlSigner;
import dev.azbito.razao.invoicing.internal.nfse.DeclarationXml;
import dev.azbito.razao.invoicing.internal.nfse.IssuedServiceInvoice;
import dev.azbito.razao.invoicing.internal.nfse.ServiceInvoiceGateway;
import dev.azbito.razao.invoicing.internal.nfse.ServiceInvoiceGateway.Caller;
import dev.azbito.razao.invoicing.internal.nfse.ServiceInvoiceGateway.Reply;
import dev.azbito.razao.invoicing.internal.nfse.ServiceInvoiceGateway.SefinUnavailableException;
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
 * Cancelamento de NFS-e. Segue o caminho da emissão: grava o pedido, manda fora da transação, aplica a
 * resposta. A apuração e o razão só mudam depois que o sistema nacional confirma. O prazo é de cada município.
 */
@Component
class ServiceInvoiceCancellation implements WorkHandler {

    static final String KIND = "SERVICE_INVOICE_CANCELLATION";

    private static final Logger log = LoggerFactory.getLogger(ServiceInvoiceCancellation.class);
    private static final int MAX_REASON = 255;

    private final ServiceInvoiceRepository invoices;
    private final ServiceInvoiceDelivery delivery;
    private final CompanyDirectory companies;
    private final ServiceInvoiceGateway gateway;
    private final DeclarationXml xml;
    private final XmlSigner signer;
    private final TaxDocumentService fiscal;
    private final WorkQueue queue;
    private final TransactionTemplate transaction;
    private final Clock clock;

    ServiceInvoiceCancellation(ServiceInvoiceRepository invoices, ServiceInvoiceDelivery delivery, CompanyDirectory companies,
                               ServiceInvoiceGateway gateway, DeclarationXml xml, XmlSigner signer, TaxDocumentService fiscal,
                               WorkQueue queue, TransactionTemplate transaction, Clock clock) {
        this.invoices = invoices;
        this.delivery = delivery;
        this.companies = companies;
        this.gateway = gateway;
        this.xml = xml;
        this.signer = signer;
        this.fiscal = fiscal;
        this.queue = queue;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** Motivo, com o código do leiaute. */
    enum Cause {
        ISSUING_ERROR("1"), NOT_PROVIDED("2"), OTHER("9");

        final String code;

        Cause(String code) {
            this.code = code;
        }
    }

    private record Request(ServiceInvoice invoice, String accessKey, String xml, Caller caller) {
    }

    ServiceInvoice.ServiceInvoiceView cancel(UUID invoiceId, Cause cause, String reason) {
        String text = NfeText.clean(reason, MAX_REASON);
        transaction.executeWithoutResult(_ -> {
            var invoice = invoices.findForUpdate(invoiceId).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.NFS_001, invoiceId));
            if (invoice.status() != Status.AUTHORIZED) {
                throw new BusinessRuleException(ErrorCode.NFS_007, Optional.ofNullable(invoice.number()).orElse("sem número"));
            }
            if (invoice.taxDocumentId() != null) {
                fiscal.requireCancellable(invoice.taxDocumentId());
            }
            var caller = delivery.caller(invoice);
            var document = xml.cancellation(invoice.environment(), invoice.accessKey(), companies.require(invoice.companyId()).taxId(),
                cause.code, text, OffsetDateTime.now(clock.withZone(InvoiceIssuing.ZONE)).truncatedTo(ChronoUnit.SECONDS));
            signer.sign(document, DeclarationXml.CANCELLATION_REQUEST, caller.certificate());
            invoice.requestCancellation(cause.code, text, TenantContext.actor().name(), Xml.write(document));
            queue.schedule(KIND, invoiceId, InvoiceDelivery.FIRST_CHECK);
        });

        var request = load(invoiceId);
        try {
            var reply = ask(request);
            if (reply.isPresent()) {
                var invoice = settle(invoiceId, reply.get());
                if (reply.get() instanceof Reply.Refused(String code, String refusal)) {
                    throw new BusinessRuleException(ErrorCode.NFS_006, List.of(Map.of("status", code, "reason", refusal)), code, refusal);
                }
                return invoice;
            }
        } catch (SefinUnavailableException e) {
            log.warn("Cancelamento da NFS-e {} sem resposta do sistema nacional: {}", request.accessKey(), e.getMessage());
        }
        return request.invoice().view();
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public Optional<Duration> run(UUID invoiceId, int attempt) {
        var request = load(invoiceId);
        if (request.invoice().status() != Status.CANCELLING) {
            return Optional.empty();
        }
        var reply = registered(request).or(() -> ask(request));
        if (reply.isEmpty()) {
            return Optional.of(WorkRunner.backoff(attempt));
        }
        settle(invoiceId, reply.get());
        return Optional.empty();
    }

    private Optional<Reply> ask(Request request) {
        Reply reply = gateway.cancel(request.caller(), request.accessKey(), request.xml());
        return reply instanceof Reply.AlreadyReceived ? registered(request) : Optional.of(reply);
    }

    private Optional<Reply> registered(Request request) {
        return gateway.findCancellation(request.caller(), request.accessKey()).map(Reply.Accepted::new);
    }

    private ServiceInvoice.ServiceInvoiceView settle(UUID invoiceId, Reply reply) {
        return transaction.execute(_ -> {
            var invoice = invoices.findForUpdate(invoiceId).orElseThrow();
            if (invoice.status() == Status.CANCELLING) {
                if (reply instanceof Reply.Accepted(String event)) {
                    invoice.cancel(IssuedServiceInvoice.cancelledAt(event, invoice.accessKey()), event);
                    if (invoice.taxDocumentId() != null) {
                        fiscal.cancelIssued(invoice.taxDocumentId(), invoice.cancelReason());
                    }
                    log.info("NFS-e {} cancelada", invoice.accessKey());
                } else if (reply instanceof Reply.Refused(String code, String reason)) {
                    invoice.cancellationRefused(code, reason);
                    log.info("Cancelamento da NFS-e {} recusado: {} {}", invoice.accessKey(), code, reason);
                }
                queue.done(KIND, invoiceId);
            }
            return invoice.view();
        });
    }

    private Request load(UUID invoiceId) {
        return transaction.execute(_ -> {
            var invoice = invoices.findById(invoiceId).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.NFS_001, invoiceId));
            return new Request(invoice, invoice.accessKey(), invoice.cancelXml(), delivery.caller(invoice));
        });
    }

    /** O evento registrado, que também se guarda e se envia ao cliente. */
    InvoiceIssuing.AuthorizedXml xml(UUID invoiceId) {
        return transaction.execute(_ -> invoices.findById(invoiceId).filter(i -> i.status() == Status.CANCELLED)
            .map(i -> new InvoiceIssuing.AuthorizedXml("EVT%s%s001.xml".formatted(i.accessKey(), DeclarationXml.CANCELLATION), i.cancelXml()))
            .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.NFS_001, invoiceId)));
    }
}
