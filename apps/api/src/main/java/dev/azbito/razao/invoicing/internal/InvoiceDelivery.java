package dev.azbito.razao.invoicing.internal;

import java.time.Duration;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.fiscal.IssuedInvoice;
import dev.azbito.razao.fiscal.PendingInvoices;
import dev.azbito.razao.fiscal.TaxDocumentService;
import dev.azbito.razao.invoicing.internal.Invoice.Status;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway.Caller;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway.Outcome;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway.Reply;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway.SefazUnavailableException;
import dev.azbito.razao.invoicing.internal.nfe.SefazMessages;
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
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Leva à SEFAZ a nota já gravada e aplica a resposta. A mesma nota nunca vira duas: o XML e a chave
 * não mudam, e quem não teve resposta pergunta pela chave antes de mandar de novo.
 */
@Component
class InvoiceDelivery implements WorkHandler, PendingInvoices {

    static final String KIND = "INVOICE_AUTHORIZATION";
    /** Maior que o tempo máximo de uma chamada à SEFAZ, para o trabalhador não atropelar quem está emitindo. */
    static final Duration FIRST_CHECK = Duration.ofSeconds(90);
    private static final Logger log = LoggerFactory.getLogger(InvoiceDelivery.class);

    /** Sem converter as datas para UTC: a nota emitida às 22h do dia 31 mudaria de mês. */
    private static final JsonMapper JSON = JsonMapper.builder()
        .disable(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE).build();

    private final InvoiceRepository invoices;
    private final CompanyDirectory companies;
    private final CertificateService certificates;
    private final SefazGateway sefaz;
    private final TaxDocumentService fiscal;
    private final WorkQueue queue;
    private final TransactionTemplate transaction;

    InvoiceDelivery(InvoiceRepository invoices, CompanyDirectory companies, CertificateService certificates, SefazGateway sefaz,
                    TaxDocumentService fiscal, WorkQueue queue, TransactionTemplate transaction) {
        this.invoices = invoices;
        this.companies = companies;
        this.certificates = certificates;
        this.sefaz = sefaz;
        this.fiscal = fiscal;
        this.queue = queue;
        this.transaction = transaction;
    }

    static String payload(IssuedInvoice invoice) {
        return JSON.writeValueAsString(invoice);
    }

    /** Primeiro envio, logo depois de gravar. Sem resposta, a nota fica aguardando e o trabalhador continua. */
    Invoice.InvoiceView send(UUID invoiceId) {
        var delivery = load(invoiceId);
        try {
            Reply reply = sefaz.authorize(delivery.caller(), delivery.xml());
            if (reply.outcome() == Outcome.ASK_AGAIN) {
                reply = sefaz.query(delivery.caller(), delivery.invoice().key()).authorization();
            }
            if (reply != null && reply.outcome() != Outcome.ASK_AGAIN) {
                return settle(invoiceId, reply);
            }
        } catch (SefazUnavailableException e) {
            log.warn("NF-e {} sem resposta da SEFAZ: {}", delivery.invoice().key(), e.getMessage());
        } catch (RuntimeException e) {
            // A nota pode já existir lá: dizer que não foi emitida faria alguém emitir outra. O trabalhador continua daqui.
            log.error("NF-e {} enviada, mas a resposta não pôde ser gravada", delivery.invoice().key(), e);
        }
        return delivery.invoice().view(null);
    }

    @Override
    public String kind() {
        return KIND;
    }

    /** Pergunta primeiro. Só manda de novo se a SEFAZ disser que não tem a nota. */
    @Override
    public Optional<Duration> run(UUID invoiceId, int attempt) {
        var delivery = load(invoiceId);
        if (delivery.invoice().status() != Status.PENDING) {
            return Optional.empty();
        }
        Reply reply = sefaz.query(delivery.caller(), delivery.invoice().key()).authorization();
        if (reply == null) {
            reply = sefaz.authorize(delivery.caller(), delivery.xml());
        }
        if (reply.outcome() == Outcome.ASK_AGAIN) {
            return Optional.of(WorkRunner.backoff(attempt));
        }
        settle(invoiceId, reply);
        return Optional.empty();
    }

    private Invoice.InvoiceView settle(UUID invoiceId, Reply reply) {
        return transaction.execute(_ -> {
            var invoice = invoices.findForUpdate(invoiceId).orElseThrow();
            if (invoice.status() == Status.PENDING) {
                if (reply.outcome() == Outcome.ACCEPTED) {
                    // Nota de homologação não tem valor fiscal: não entra no razão nem na apuração.
                    UUID documentId = invoice.environment() == Environment.TEST ? null
                        : fiscal.registerIssuedSale(invoice.companyId(), JSON.readValue(invoice.pendingPayload(), IssuedInvoice.class));
                    invoice.authorize(reply, documentId, SefazMessages.authorizedInvoice(invoice.xml(), reply.xml()));
                    log.info("NF-e {} autorizada, protocolo {}", invoice.key(), reply.protocol());
                } else {
                    invoice.reject(reply);
                    log.info("NF-e {} rejeitada: {} {}", invoice.key(), reply.code(), reply.reason());
                }
                queue.done(KIND, invoiceId);
            }
            return invoice.view(null);
        });
    }

    private Delivery load(UUID invoiceId) {
        return transaction.execute(_ -> {
            var invoice = invoices.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMI_005, invoiceId));
            var company = companies.require(invoice.companyId());
            return new Delivery(invoice, invoice.xml(),
                new Caller(company.state(), invoice.environment(), certificates.require(company)));
        });
    }

    @Override
    public void requireNone(List<UUID> companyIds, YearMonth period) {
        long waiting = invoices.waiting(companyIds, period.atDay(1));
        if (waiting > 0) {
            throw new BusinessRuleException(ErrorCode.APU_008, period.toString(), waiting);
        }
    }

    private record Delivery(Invoice invoice, String xml, Caller caller) {
    }
}
