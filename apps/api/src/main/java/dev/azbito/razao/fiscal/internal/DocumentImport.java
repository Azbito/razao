package dev.azbito.razao.fiscal.internal;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.companies.Regime;
import dev.azbito.razao.fiscal.CollectionCalendar;
import dev.azbito.razao.fiscal.Counterparty;
import dev.azbito.razao.fiscal.DocumentAmounts;
import dev.azbito.razao.fiscal.DocumentTaxes;
import dev.azbito.razao.fiscal.OperationType;
import dev.azbito.razao.fiscal.internal.TaxDocument.Source;
import dev.azbito.razao.fiscal.internal.TaxDocument.Status;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResult;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResult.CalculatedItem;
import dev.azbito.razao.fiscal.internal.xml.InvoiceXml;
import dev.azbito.razao.fiscal.internal.xml.InvoiceXml.Content;
import dev.azbito.razao.fiscal.internal.xml.InvoiceXml.ImportedCancellation;
import dev.azbito.razao.fiscal.internal.xml.InvoiceXml.ImportedInvoice;
import dev.azbito.razao.fiscal.internal.xml.InvoiceXml.Party;
import dev.azbito.razao.platform.clock.BusinessCalendar;
import dev.azbito.razao.platform.errors.ApplicationException;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.Messages;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;
import dev.azbito.razao.platform.tenancy.TenantContext;
import dev.azbito.razao.platform.xml.SafeXml;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Importa XML de compras e vendas: NF-e, NFC-e e NFS-e. Os tributos vêm da própria nota, que é o que a Receita também lê: nada
 * é recalculado. Cada arquivo é gravado sozinho, e um com erro não atrapalha os outros.
 */
@Service
class DocumentImport {

    /** Cada um segura uma conexão do banco: poucos, para sobrar para quem está usando as telas. */
    private static final int WORKERS = 4;
    private static final Logger log = LoggerFactory.getLogger(DocumentImport.class);

    private final TaxDocumentRegistry registry;
    private final TaxDocumentRepository documents;
    private final DocumentXmlRepository files;
    private final CompanyDirectory companies;
    private final SimplifiedTax simplified;
    private final CollectionCalendar collection;
    private final BusinessCalendar calendar;
    private final TransactionTemplate transaction;
    private final Messages messages;

    DocumentImport(TaxDocumentRegistry registry, TaxDocumentRepository documents, DocumentXmlRepository files,
                   CompanyDirectory companies, SimplifiedTax simplified, CollectionCalendar collection, BusinessCalendar calendar,
                   TransactionTemplate transaction, Messages messages) {
        this.registry = registry;
        this.documents = documents;
        this.files = files;
        this.companies = companies;
        this.simplified = simplified;
        this.collection = collection;
        this.calendar = calendar;
        this.transaction = transaction;
        this.messages = messages;
    }

    enum Outcome { REGISTERED, CANCELLED, DUPLICATE, REFUSED }

    /** @param code motivo da recusa ou da repetição, com o texto em {@code detail} */
    record Line(String file, Outcome outcome, @Nullable TaxDocumentView document, @Nullable String code, @Nullable String detail) {
    }

    record Report(int registered, int cancelled, int duplicates, int refused, List<Line> files) {
    }

    Report run(UUID companyId, List<UploadedFiles.File> uploads) {
        CompanyInfo company = companies.require(companyId);
        List<UploadedFiles.File> expanded = UploadedFiles.expand(uploads);
        if (expanded.isEmpty()) {
            throw new BusinessRuleException(ErrorCode.FIS_021).at("files");
        }
        List<Entry> entries = concurrently(expanded, DocumentImport::read);
        markRepeated(entries);
        // Os cancelamentos por último: a nota cancelada pode estar no mesmo pacote.
        concurrently(entries.stream().filter(e -> e.waiting(ImportedInvoice.class)).toList(), e -> e.settle(() -> register(company, e)));
        concurrently(entries.stream().filter(e -> e.waiting(ImportedCancellation.class)).toList(), e -> e.settle(() -> cancel(company, e)));

        var lines = entries.stream().map(this::line).toList();
        return new Report(count(lines, Outcome.REGISTERED), count(lines, Outcome.CANCELLED), count(lines, Outcome.DUPLICATE),
            count(lines, Outcome.REFUSED), lines);
    }

    @Transactional(readOnly = true)
    public StoredXml xml(UUID documentId) {
        var document = registry.require(documentId).view(false);
        byte[] xml = files.findById(documentId)
            .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.FIS_029, documentId)).xml();
        return new StoredXml(document.accessKey() + ".xml", xml);
    }

    record StoredXml(String name, byte[] content) {
    }

    // ------------------------------------------------------------------ um arquivo

    private static final class Entry {

        private final UploadedFiles.File file;
        private Content content;
        private Outcome outcome;
        private TaxDocumentView document;
        private ApplicationException problem;

        private Entry(UploadedFiles.File file) {
            this.file = file;
        }

        private boolean waiting(Class<? extends Content> type) {
            return outcome == null && type.isInstance(content);
        }

        private Entry settle(Runnable action) {
            try {
                action.run();
            } catch (ApplicationException e) {
                outcome = e.code() == ErrorCode.FIS_004 ? Outcome.DUPLICATE : Outcome.REFUSED;
                problem = e;
            } catch (DataIntegrityViolationException e) {
                outcome = Outcome.DUPLICATE; // outra importação gravou a mesma nota neste instante
                problem = new BusinessRuleException(ErrorCode.GER_002);
            } catch (RuntimeException e) {
                log.error("Erro inesperado ao importar um XML", e);
                outcome = Outcome.REFUSED;
                problem = new ApplicationException(ErrorCode.GER_999);
            }
            return this;
        }

        private void done(Outcome outcome, TaxDocumentView document) {
            this.outcome = outcome;
            this.document = document;
        }
    }

    private static Entry read(UploadedFiles.File file) {
        var entry = new Entry(file);
        return entry.settle(() -> {
            try {
                entry.content = InvoiceXml.read(SafeXml.read(file.content()));
            } catch (IllegalArgumentException e) {
                throw new BusinessRuleException(ErrorCode.FIS_021);
            }
        });
    }

    private static void markRepeated(List<Entry> entries) {
        var seen = new HashSet<String>();
        for (Entry e : entries) {
            if (e.content instanceof ImportedInvoice invoice && !seen.add(invoice.key())) {
                e.settle(() -> {
                    throw new BusinessRuleException(ErrorCode.FIS_004, invoice.key());
                });
            }
        }
    }

    private void register(CompanyInfo company, Entry entry) {
        var parsed = parse(company, (ImportedInvoice) entry.content, null);
        entry.done(Outcome.REGISTERED, transaction.execute(_ -> {
            var saved = store(company, parsed, Source.IMPORTED);
            files.save(new DocumentXml(saved.id(), company.tenantId(), entry.file.content()));
            return saved.view(false);
        }));
    }

    /**
     * NFS-e que o sistema nacional acabou de autorizar para esta empresa. Os valores são os da própria nota:
     * o ISS, a CBS e o IBS do serviço quem calcula é ele. Roda na transação do chamador.
     */
    TaxDocument registerIssued(UUID companyId, String authorizedXml, @Nullable String activityCode) {
        CompanyInfo company = companies.require(companyId);
        if (!(InvoiceXml.read(SafeXml.read(authorizedXml)) instanceof ImportedInvoice invoice)) {
            throw new BusinessRuleException(ErrorCode.FIS_021);
        }
        return store(company, parse(company, invoice, activityCode), Source.ISSUED);
    }

    private record Parsed(NewTaxDocument document, Counterparty counterparty, DocumentAmounts amounts, CalculationResult taxes) {
    }

    /** @param activityCode atividade do Simples para os itens que não a informam */
    private Parsed parse(CompanyInfo company, ImportedInvoice invoice, @Nullable String activityCode) {
        OperationType type = direction(company, invoice);
        Party other = company.taxId().equals(invoice.issuer().taxId()) ? invoice.recipient() : invoice.issuer();
        var counterparty = other == null ? new Counterparty(null, null) : new Counterparty(other.taxId(), other.name());
        var document = document(type, invoice, activityCode);
        DocumentChecks.requireNotFuture(document, calendar.today());
        boolean simplifiedSale = type == OperationType.SALE && company.regime() == Regime.SIMPLIFIED;
        CalculationResult taxes = simplifiedSale ? simplified.calculate(company, document) : taxes(invoice, document);
        return new Parsed(document, counterparty, amounts(invoice, document, taxes.totals()), taxes);
    }

    private TaxDocument store(CompanyInfo company, Parsed parsed, Source source) {
        return registry.registerCalculated(company, parsed.document(), parsed.counterparty(), source, parsed.amounts(), parsed.taxes());
    }

    /** Venda se esta empresa emitiu; compra se ela é a destinatária ou se emitiu a própria nota de entrada. */
    private static OperationType direction(CompanyInfo company, ImportedInvoice invoice) {
        String recipient = invoice.recipient() == null ? null : invoice.recipient().taxId();
        if (company.taxId().equals(invoice.issuer().taxId())) {
            return invoice.outgoing() ? OperationType.SALE : OperationType.PURCHASE;
        }
        if (!company.taxId().equals(recipient)) {
            throw new BusinessRuleException(ErrorCode.FIS_026, String.valueOf(invoice.issuer().taxId()),
                Objects.requireNonNullElse(recipient, "consumidor sem CPF"));
        }
        if (!invoice.outgoing()) {
            throw new BusinessRuleException(ErrorCode.FIS_025);
        }
        return OperationType.PURCHASE;
    }

    private static NewTaxDocument document(OperationType type, ImportedInvoice invoice, @Nullable String activityCode) {
        return new NewTaxDocument(type, invoice.model(), invoice.key(), invoice.number(), invoice.issuedAt(),
            invoice.items().stream().map(i -> new NewTaxDocument.Item(i.description(), i.commodityCode(), i.serviceCode(),
                i.serviceListCode(), i.taxSituation(), i.taxClassification(),
                i.quantity(), i.unit(), i.value(), null, null, null, null, null,
                i.activityCode() == null ? activityCode : i.activityCode())).toList(),
            invoice.series(), null, invoice.totals().ipi(), invoice.totals().icmsSt(), null, null, invoice.competence(), true);
    }

    private static CalculationResult taxes(ImportedInvoice invoice, NewTaxDocument document) {
        var items = new ArrayList<CalculatedItem>();
        for (int i = 0; i < invoice.items().size(); i++) {
            var item = invoice.items().get(i);
            items.add(new CalculatedItem(i + 1, item.taxSituation(), item.taxClassification(), item.base(), item.cbs().rate(), item.cbs().amount(),
                item.ibsState().rate(), item.ibsState().amount(), item.ibsCity().rate(), item.ibsCity().amount(), item.selectiveTax(),
                null, null, null, null));
        }
        return new CalculationResult(List.copyOf(items), new DocumentTaxes(document.operationAmount(), sum(items, CalculatedItem::cbs),
            sum(items, CalculatedItem::ibsState), sum(items, CalculatedItem::ibsCity), sum(items, CalculatedItem::selectiveTax)), false);
    }

    /**
     * O total é o que a nota diz. Sem {@code vNFTot}, CBS, IBS e Imposto Seletivo entram por fora se já são
     * cobrados. A NFS-e soma os dois desde janeiro de 2027, mas o cliente só paga por eles a partir de março.
     */
    private DocumentAmounts amounts(ImportedInvoice invoice, NewTaxDocument document, DocumentTaxes taxes) {
        var t = invoice.totals();
        boolean collected = collection.collected(document.taxDate());
        BigDecimal total = t.withReform();
        if (document.servicesOnly() && !collected) {
            total = t.invoice();
        } else if (total == null) {
            total = collected && !invoice.issuerSimplified()
                ? t.invoice().add(taxes.cbs()).add(taxes.ibs()).add(taxes.selectiveTax()) : t.invoice();
        }
        return new DocumentAmounts(total, t.icms(), t.pis(), t.cofins(), t.ipi(), t.icmsSt(), t.iss(), t.issWithheld(),
            t.federalWithheld());
    }

    private void cancel(CompanyInfo company, Entry entry) {
        var cancellation = (ImportedCancellation) entry.content;
        var document = documents.findFirstByCompanyIdAndAccessKeyOrderByCreatedAtDesc(company.id(), cancellation.accessKey())
            .orElseThrow(() -> new BusinessRuleException(ErrorCode.FIS_027, cancellation.accessKey()));
        if (document.status() == Status.CANCELLED) {
            entry.done(Outcome.DUPLICATE, document.view(false));
            entry.problem = new BusinessRuleException(ErrorCode.FIS_013, document.number());
            return;
        }
        entry.done(Outcome.CANCELLED, registry.cancel(document.id(), cancellation.reason()));
    }

    // ------------------------------------------------------------------ apoio

    private Line line(Entry e) {
        return new Line(e.file.name(), e.outcome, e.document, e.problem == null ? null : e.problem.code().code(),
            e.problem == null ? null
                : messages.text(e.problem.code(), LocaleContextHolder.getLocale(), e.problem.arguments()));
    }

    private static int count(List<Line> lines, Outcome outcome) {
        return (int) lines.stream().filter(l -> l.outcome() == outcome).count();
    }

    private static BigDecimal sum(List<CalculatedItem> items, Function<CalculatedItem, BigDecimal> field) {
        return items.stream().map(field).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    /** Poucas de cada vez, com o escritório e o usuário do pedido ligados em cada linha de execução. */
    private static <T, R> List<R> concurrently(List<T> units, Function<T, R> work) {
        UUID tenant = TenantContext.require();
        var actor = TenantContext.actor();
        try (var executor = Executors.newFixedThreadPool(WORKERS, Thread.ofVirtual().name("import-", 0).factory())) {
            return executor.invokeAll(units.stream()
                    .map(u -> (Callable<R>) () -> TenantContext.<R, RuntimeException>call(tenant, actor, () -> work.apply(u))).toList())
                .stream().map(Future::resultNow).toList();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Importação interrompida", e);
        }
    }
}
