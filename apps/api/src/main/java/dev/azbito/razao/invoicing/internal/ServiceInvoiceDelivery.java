package dev.azbito.razao.invoicing.internal;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.companies.Regime;
import dev.azbito.razao.fiscal.CollectionCalendar;
import dev.azbito.razao.fiscal.PendingInvoices;
import dev.azbito.razao.fiscal.TaxDocumentService;
import dev.azbito.razao.invoicing.internal.ServiceInvoice.Status;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Leva ao sistema nacional a declaração já gravada e aplica a resposta. A mesma declaração nunca vira duas
 * notas: quem não teve resposta pergunta por ela antes de mandar de novo.
 */
@Component
class ServiceInvoiceDelivery implements WorkHandler, PendingInvoices {

    static final String KIND = "SERVICE_INVOICE_AUTHORIZATION";

    private static final Logger log = LoggerFactory.getLogger(ServiceInvoiceDelivery.class);

    private final ServiceInvoiceRepository invoices;
    private final CompanyDirectory companies;
    private final CertificateService certificates;
    private final ServiceInvoiceGateway gateway;
    private final TaxDocumentService fiscal;
    private final CollectionCalendar collection;
    private final WorkQueue queue;
    private final TransactionTemplate transaction;

    ServiceInvoiceDelivery(ServiceInvoiceRepository invoices, CompanyDirectory companies, CertificateService certificates,
                           ServiceInvoiceGateway gateway, TaxDocumentService fiscal, CollectionCalendar collection, WorkQueue queue,
                           TransactionTemplate transaction) {
        this.invoices = invoices;
        this.companies = companies;
        this.certificates = certificates;
        this.gateway = gateway;
        this.fiscal = fiscal;
        this.collection = collection;
        this.queue = queue;
        this.transaction = transaction;
    }

    private record Delivery(ServiceInvoice invoice, String xml, Caller caller) {
    }

    /** Primeiro envio, logo depois de gravar. Sem resposta, a nota fica aguardando e o trabalhador continua. */
    ServiceInvoice.ServiceInvoiceView send(UUID invoiceId) {
        var delivery = load(invoiceId);
        try {
            var reply = ask(delivery);
            if (reply.isPresent()) {
                return settle(invoiceId, reply.get());
            }
        } catch (SefinUnavailableException e) {
            log.warn("{} sem resposta do sistema nacional: {}", delivery.invoice().declarationId(), e.getMessage());
        } catch (RuntimeException e) {
            // A nota pode já existir lá: dizer que não foi emitida faria alguém emitir outra. O trabalhador continua daqui.
            log.error("{} enviada, mas a resposta não pôde ser gravada", delivery.invoice().declarationId(), e);
        }
        return delivery.invoice().view();
    }

    @Override
    public String kind() {
        return KIND;
    }

    /** Pergunta primeiro. Só manda de novo se o sistema nacional disser que não tem a nota. */
    @Override
    public Optional<Duration> run(UUID invoiceId, int attempt) {
        var delivery = load(invoiceId);
        if (delivery.invoice().status() != Status.PENDING) {
            return Optional.empty();
        }
        var reply = existing(delivery).or(() -> ask(delivery));
        if (reply.isEmpty()) {
            return Optional.of(WorkRunner.backoff(attempt));
        }
        settle(invoiceId, reply.get());
        return Optional.empty();
    }

    /** Vazio quando o sistema nacional diz que já recebeu a declaração, mas ainda não mostra a nota. */
    private Optional<Reply> ask(Delivery delivery) {
        Reply reply = gateway.issue(delivery.caller(), delivery.xml());
        return reply instanceof Reply.AlreadyReceived ? existing(delivery) : Optional.of(reply);
    }

    private Optional<Reply> existing(Delivery delivery) {
        return gateway.find(delivery.caller(), delivery.invoice().declarationId()).map(Reply.Accepted::new);
    }

    private ServiceInvoice.ServiceInvoiceView settle(UUID invoiceId, Reply reply) {
        return transaction.execute(_ -> {
            var invoice = invoices.findForUpdate(invoiceId).orElseThrow();
            if (invoice.status() == Status.PENDING) {
                if (reply instanceof Reply.Accepted(String xml)) {
                    authorize(invoice, xml);
                } else if (reply instanceof Reply.Refused(String code, String reason)) {
                    invoice.reject(code, reason);
                    log.info("{} recusada: {} {}", invoice.declarationId(), code, reason);
                }
                queue.done(KIND, invoiceId);
            }
            return invoice.view();
        });
    }

    private void authorize(ServiceInvoice invoice, String xml) {
        var issued = IssuedServiceInvoice.read(xml);
        if (!issued.declarationId().equals(invoice.declarationId())) {
            throw new IllegalStateException("Resposta de " + issued.declarationId() + " para " + invoice.declarationId());
        }
        // Nota de teste não tem valor fiscal: não entra no razão nem na apuração.
        UUID documentId = invoice.environment() == Environment.TEST ? null
            : fiscal.registerIssuedServiceInvoice(invoice.companyId(), xml, invoice.activityCode());
        boolean added = collection.collected(invoice.competence())
            && companies.require(invoice.companyId()).regime() == Regime.REGULAR;
        BigDecimal net = added ? issued.netAmount().add(issued.cbs()).add(issued.ibs()) : issued.netAmount();
        invoice.authorize(issued, new ServiceInvoice.Values(issued.iss(), issued.withheld(), issued.cbs(), issued.ibs(), net),
            documentId, xml);
        log.info("NFS-e {} autorizada para {}", issued.accessKey(), invoice.declarationId());
    }

    private Delivery load(UUID invoiceId) {
        return transaction.execute(_ -> {
            var invoice = invoices.findById(invoiceId).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.NFS_001, invoiceId));
            return new Delivery(invoice, invoice.xml(), caller(invoice));
        });
    }

    /** Dentro da transação de quem chama. */
    Caller caller(ServiceInvoice invoice) {
        var company = companies.require(invoice.companyId());
        return new Caller(invoice.environment(), certificates.require(company, gateway.simulated()), company.legalName());
    }

    @Override
    public void requireNone(List<UUID> companyIds, YearMonth period) {
        long waiting = invoices.waiting(companyIds, period.atDay(1));
        if (waiting > 0) {
            throw new BusinessRuleException(ErrorCode.APU_008, period.toString(), waiting);
        }
    }
}
