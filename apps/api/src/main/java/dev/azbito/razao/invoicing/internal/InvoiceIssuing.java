package dev.azbito.razao.invoicing.internal;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.companies.TaxId;
import dev.azbito.razao.fiscal.CalculatedTaxes;
import dev.azbito.razao.fiscal.DocumentTaxes;
import dev.azbito.razao.fiscal.IssuedInvoice;
import dev.azbito.razao.fiscal.PeriodGuard;
import dev.azbito.razao.fiscal.TaxDocumentService;
import dev.azbito.razao.invoicing.internal.nfe.InvoiceXmlBuilder;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.invoicing.internal.nfe.SchemaValidator;
import dev.azbito.razao.invoicing.internal.nfe.Xml;
import dev.azbito.razao.invoicing.internal.nfe.XmlSigner;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;
import dev.azbito.razao.platform.jobs.WorkQueue;
import dev.azbito.razao.platform.web.PageOf;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Emite NF-e.
 * <ol>
 *   <li>Resolve o perfil (pedido → empresa → padrão do escritório) e valida o destinatário.</li>
 *   <li>Calcula CBS e IBS <b>fora</b> da transação.</li>
 *   <li>Numa transação curta: reserva o número, monta, assina e confere o XML com o leiaute oficial e
 *       grava a nota como {@code PENDING}, com um trabalho na fila para o caso de a resposta se perder.</li>
 *   <li>Sem transação aberta, envia à SEFAZ ({@link InvoiceDelivery}) e aplica a resposta: autorizada, vira
 *       venda registrada; rejeitada, o número volta a ficar livre.</li>
 * </ol>
 * Ver ADR 0006.
 */
@Service
class InvoiceIssuing {

    static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");

    private final CompanyDirectory companies;
    private final InvoiceSettingsRepository settings;
    private final InvoiceProfileRepository profiles;
    private final InvoiceRepository invoices;
    private final InvoiceDelivery delivery;
    private final CertificateService certificates;
    private final TaxDocumentService fiscal;
    private final PeriodGuard periods;
    private final InvoicePreparer preparer;
    private final InvoiceXmlBuilder builder;
    private final XmlSigner signer;
    private final SchemaValidator schema;
    private final WorkQueue queue;
    private final TransactionTemplate transaction;
    private final Clock clock;

    InvoiceIssuing(CompanyDirectory companies, InvoiceSettingsRepository settings, InvoiceProfileRepository profiles,
                      InvoiceRepository invoices, InvoiceDelivery delivery, CertificateService certificates, TaxDocumentService fiscal,
                      PeriodGuard periods, InvoicePreparer preparer, InvoiceXmlBuilder builder, XmlSigner signer,
                      SchemaValidator schema, WorkQueue queue, TransactionTemplate transaction, Clock clock) {
        this.companies = companies;
        this.settings = settings;
        this.profiles = profiles;
        this.invoices = invoices;
        this.delivery = delivery;
        this.certificates = certificates;
        this.fiscal = fiscal;
        this.periods = periods;
        this.preparer = preparer;
        this.builder = builder;
        this.signer = signer;
        this.schema = schema;
        this.queue = queue;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** @return a nota autorizada ou, se a SEFAZ não respondeu, ainda aguardando */
    Invoice.InvoiceView issue(UUID companyId, NewInvoice request) {
        var context = context(companyId, request);
        var certificate = certificates.require(context.company());
        var draft = draft(context, request);
        CalculatedTaxes taxes = fiscal.calculate(companyId, draft.issuedAt(), draft.taxable());

        UUID id = transaction.execute(_ -> {
            var config = settings.findForUpdateByCompanyId(companyId)
                .orElseThrow(() -> new BusinessRuleException(ErrorCode.EMI_002, companyId));
            int number = nextNumber(companyId, config);
            boolean production = config.environment() == Environment.PRODUCTION;
            if (production) {
                periods.requireOpen(companyId, YearMonth.from(draft.issuedAt()));
                if (fiscal.saleNumberTaken(companyId, String.valueOf(config.series()), String.valueOf(number))) {
                    throw new BusinessRuleException(ErrorCode.EMI_020, number, config.series());
                }
            }
            PreparedInvoice invoice = preparer.prepare(draft.with(config), number, taxes);
            var doc = builder.build(invoice);
            signer.sign(doc, certificate);
            String xml = Xml.write(doc);
            requireValid(xml);

            var issued = new IssuedInvoice(invoice.key().value(), String.valueOf(invoice.series()), String.valueOf(number),
                invoice.issuedAt(), invoice.recipient().counterparty(), draft.taxable(), taxes, invoice.amounts());
            var pending = invoices.save(Invoice.pending(context.company().tenantId(), companyId, context.profile().id(), invoice,
                taxes.totals(), xml, production ? InvoiceDelivery.payload(issued) : null));
            config.numberTaken(number);
            queue.schedule(InvoiceDelivery.KIND, pending.id(), InvoiceDelivery.FIRST_CHECK);
            return pending.id();
        });

        var invoice = delivery.send(id);
        if (invoice.status() == Invoice.Status.REJECTED) {
            String reason = String.valueOf(invoice.statusReason());
            throw new BusinessRuleException(ErrorCode.EMI_004,
                List.of(Map.of("status", invoice.statusCode(), "reason", reason, "invoiceId", id.toString())), invoice.statusCode(), reason);
        }
        return invoice;
    }

    /** O número da última rejeitada, se ninguém o usou depois; senão, o próximo da sequência. */
    private int nextNumber(UUID companyId, InvoiceSettings config) {
        return invoices.freeNumber(companyId, config.environment(), config.series(), InvoiceRepository.NUMBER_IS_TAKEN)
            .filter(free -> free < config.nextNumber())
            .orElseGet(config::nextNumber);
    }

    /** Erro de leiaute aparece aqui, com o campo, em vez de virar uma rejeição genérica da SEFAZ. */
    private void requireValid(String xml) {
        var errors = schema.validateInvoice(xml);
        if (!errors.isEmpty()) {
            throw new BusinessRuleException(ErrorCode.EMI_011,
                errors.stream().map(e -> Map.of("reason", e)).toList(), errors.getFirst());
        }
    }

    private InvoicePreparer.Draft draft(Context context, NewInvoice request) {
        return preparer.draft(context.company(), context.config(), context.profile(), request,
            OffsetDateTime.now(clock.withZone(ZONE)).truncatedTo(ChronoUnit.SECONDS));
    }

    /** Mostra o que seria emitido (perfil aplicado, CFOP, todos os tributos) sem numerar nem enviar. */
    InvoicePreview preview(UUID companyId, NewInvoice request) {
        var context = context(companyId, request);
        var draft = draft(context, request);
        var taxes = fiscal.calculate(companyId, draft.issuedAt(), draft.taxable());
        int number = transaction.execute(_ -> nextNumber(companyId, context.config()));
        var invoice = preparer.prepare(draft, number, taxes);
        return new InvoicePreview(context.profile().id(), context.profile().name(), invoice.operationDescription(), invoice.series(),
            invoice.number(), invoice.environment(), invoice.interstate(), invoice.items(), invoice.productsTotal(),
            taxes.totals(), taxes.simulated(), invoice.payable(), invoice.taxLayout(), invoice.finalConsumer());
    }

    @Transactional(readOnly = true)
    public PageOf<Invoice.InvoiceView> list(UUID companyId, YearMonth period, Invoice.Status status, String search,
                                                    int page, int size) {
        companies.require(companyId);
        return PageOf.of(invoices.search(companyId, period.atDay(1),
            status == null ? List.of(Invoice.Status.values()) : List.of(status), PageOf.like(search), PageRequest.of(page, size)),
            n -> n.view(null));
    }

    /**
     * O nfeProc: NF-e assinada + protocolo. É o arquivo que se guarda por 5 anos e se envia ao cliente.
     * A nota que ainda espera a SEFAZ, ou que ela recusou, devolve só a NF-e assinada.
     */
    @Transactional(readOnly = true)
    public AuthorizedXml xml(UUID id) {
        var invoice = invoices.findById(id).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMI_005, id));
        String suffix = invoice.protocol() == null ? "-nfe.xml" : "-procNFe.xml";
        return new AuthorizedXml(invoice.key().value() + suffix, invoice.xml());
    }

    private Context context(UUID companyId, NewInvoice request) {
        String document = TaxId.normalize(request.recipient().taxId());
        if (!TaxId.valid(document)) {
            throw new BusinessRuleException(ErrorCode.EMI_006, request.recipient().taxId()).at("recipient.taxId");
        }
        return transaction.execute(status -> {
            status.setRollbackOnly();
            CompanyInfo company = companies.require(companyId);
            var config = settings.findById(companyId)
                .orElseThrow(() -> new BusinessRuleException(ErrorCode.EMI_002, companyId));
            InvoiceProfile profile = profile(request.profileId(), config);
            return new Context(company, config, profile);
        });
    }

    private InvoiceProfile profile(UUID request, InvoiceSettings config) {
        if (request != null) {
            return profiles.findById(request).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMI_001, request));
        }
        if (config.defaultProfileId() != null) {
            return profiles.findById(config.defaultProfileId()).orElseThrow();
        }
        return profiles.findByOfficeDefaultTrue().orElseThrow(() -> new BusinessRuleException(ErrorCode.EMI_003));
    }

    private record Context(CompanyInfo company, InvoiceSettings config, InvoiceProfile profile) {
    }

    record AuthorizedXml(String fileName, String content) {
    }

    /**
     * @param number     próximo número; pode mudar até a emissão
     * @param totalAmount o que o cliente paga; maior que {@code productsAmount} quando CBS e IBS são cobrados por fora
     */
    record InvoicePreview(
        UUID profileId,
        String profileName,
        String operationDescription,
        int series,
        int number,
        PreparedInvoice.Environment environment,
        boolean interstate,
        List<PreparedInvoice.Item> items,
        BigDecimal productsAmount,
        DocumentTaxes reformTaxes,
        boolean simulatedCalculation,
        BigDecimal totalAmount,
        PreparedInvoice.TaxLayout taxLayout,
        boolean finalConsumer) {
    }
}
