package dev.azbito.razao.fiscal.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.companies.Regime;
import dev.azbito.razao.fiscal.CollectionCalendar;
import dev.azbito.razao.fiscal.Counterparty;
import dev.azbito.razao.fiscal.DocumentAmounts;
import dev.azbito.razao.fiscal.OperationType;
import dev.azbito.razao.fiscal.PeriodGuard;
import dev.azbito.razao.fiscal.internal.TaxDocument.CreditSource;
import dev.azbito.razao.fiscal.internal.TaxDocument.CreditStatus;
import dev.azbito.razao.fiscal.internal.TaxDocument.Source;
import dev.azbito.razao.fiscal.internal.TaxDocument.Status;
import dev.azbito.razao.fiscal.internal.calculator.CalculationRequest;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResult;
import dev.azbito.razao.fiscal.internal.calculator.TaxCalculator;
import dev.azbito.razao.platform.clock.BusinessCalendar;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;
import dev.azbito.razao.platform.errors.UnavailableDependencyException;
import dev.azbito.razao.platform.web.PageOf;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

/**
 * Registra documentos fiscais.
 * <p>
 * A chamada HTTP à calculadora acontece <b>fora</b> da transação do banco: uma calculadora
 * lenta não segura conexão do pool. Só depois do cálculo abre a transação que grava o
 * documento e publica o evento (outbox).
 */
@Service
class TaxDocumentRegistry {

    /** A partir deste ano a calculadora exige alíquotas nominais informadas. */
    static final int INFORMED_RATES_YEAR = 2027;

    private final TaxDocumentRepository repository;
    private final CompanyDirectory companies;
    private final TaxCalculator calculator;
    private final TaxRateTable rates;
    private final CollectionCalendar collection;
    private final PeriodGuard periods;
    private final BusinessCalendar calendar;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;
    private final SimplifiedTax simplified;

    TaxDocumentRegistry(TaxDocumentRepository repository, CompanyDirectory companies, TaxCalculator calculator,
                       TaxRateTable rates, CollectionCalendar collection, PeriodGuard periods, BusinessCalendar calendar,
                       ApplicationEventPublisher events, TransactionTemplate transaction, SimplifiedTax simplified) {
        this.repository = repository;
        this.companies = companies;
        this.calculator = calculator;
        this.rates = rates;
        this.collection = collection;
        this.periods = periods;
        this.calendar = calendar;
        this.events = events;
        this.transaction = transaction;
        this.simplified = simplified;
    }

    TaxDocumentView register(UUID companyId, NewTaxDocument request) {
        CompanyInfo company = companies.require(companyId);
        Counterparty counterparty = DocumentChecks.check(request, company, calendar.today());
        requireUnique(companyId, request, counterparty);
        CalculationResult result = calculate(company, request);
        return transaction.execute(_ ->
            store(company, request, counterparty, Source.MANUAL, amounts(company, request, result), result).view(true));
    }

    /** Só calcula, sem gravar. Usado na emissão de NF-e, antes de montar o XML. */
    CalculationResult calculate(UUID companyId, NewTaxDocument request) {
        return calculate(companies.require(companyId), request);
    }

    /** Grava com cálculo e valores já prontos (nota emitida aqui ou lida de um XML). Roda na transação do chamador. */
    TaxDocument registerCalculated(CompanyInfo company, NewTaxDocument request, Counterparty counterparty, Source source,
                                       DocumentAmounts amounts, CalculationResult result) {
        requireUnique(company.id(), request, counterparty);
        return store(company, request, counterparty, source, amounts, result);
    }

    private TaxDocument store(CompanyInfo company, NewTaxDocument request, Counterparty counterparty, Source source,
                                   DocumentAmounts amounts, CalculationResult result) {
        YearMonth issued = YearMonth.from(request.taxDate());
        YearMonth period = issued;
        if (request.type() == OperationType.SALE) {
            periods.requireOpen(company.id(), issued);
        } else {
            // Compra que chegou depois do mês fechado entra no primeiro mês aberto, sem reabrir nada.
            period = periods.firstOpenFrom(company.id(), issued);
        }
        boolean givesCredit = request.type() == OperationType.PURCHASE && request.generatesCredit()
            && company.regime() == Regime.REGULAR;
        boolean simplifiedSale = simplifiedSale(company, request);
        var document = TaxDocument.register(new TaxDocument.Registration(UUID.randomUUID(), company.tenantId(),
            company.id(), source, period, counterparty, amounts, collection.collected(issued) && !simplifiedSale, givesCredit,
            simplifiedSale), request, result);
        repository.save(document);
        events.publishEvent(document.registeredEvent());
        return document;
    }

    /** Total = itens + IPI + ICMS-ST, mais CBS, IBS e IS quando já são cobrados (no teste são só destaque). */
    private DocumentAmounts amounts(CompanyInfo company, NewTaxDocument request, CalculationResult result) {
        BigDecimal ipi = Objects.requireNonNullElse(request.ipi(), BigDecimal.ZERO);
        BigDecimal icmsSt = Objects.requireNonNullElse(request.icmsSt(), BigDecimal.ZERO);
        BigDecimal base = collection.collected(request.taxDate()) && !simplifiedSale(company, request)
            ? result.totals().totalAmount() : result.totals().operationAmount();
        return new DocumentAmounts(base.add(ipi).add(icmsSt), sum(request, NewTaxDocument.Item::icms),
            sum(request, NewTaxDocument.Item::pis), sum(request, NewTaxDocument.Item::cofins), ipi, icmsSt, request.iss(),
            request.issWithheld() ? request.iss() : BigDecimal.ZERO, request.federalWithheld());
    }

    private static BigDecimal sum(NewTaxDocument request, Function<NewTaxDocument.Item, BigDecimal> field) {
        return request.items().stream().map(field).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Quem vende pelo Simples paga CBS e IBS dentro do preço, na guia única: nada é somado à nota. */
    private static boolean simplifiedSale(CompanyInfo company, NewTaxDocument request) {
        return request.type() == OperationType.SALE && company.regime() == Regime.SIMPLIFIED;
    }

    private CalculationResult calculate(CompanyInfo company, NewTaxDocument request) {
        if (simplifiedSale(company, request)) {
            return simplified.calculate(company, request);
        }
        var operation = buildRequest(UUID.randomUUID(), company, request);
        try {
            return calculator.calculate(operation, request.operationAmount());
        } catch (ResourceAccessException | HttpServerErrorException e) {
            throw new UnavailableDependencyException(ErrorCode.FIS_003, e);
        }
    }

    private void requireUnique(UUID companyId, NewTaxDocument request, Counterparty counterparty) {
        if (request.accessKey() != null
            && repository.existsByCompanyIdAndAccessKeyAndStatus(companyId, request.accessKey(), Status.ACTIVE)) {
            throw new BusinessRuleException(ErrorCode.FIS_004, request.accessKey()).at("accessKey");
        }
        String supplier = request.type() == OperationType.PURCHASE ? Objects.requireNonNullElse(counterparty.taxId(), "") : "";
        if (repository.existsNumber(companyId, request.type(), request.model(), Objects.requireNonNullElse(request.series(), ""),
                request.number(), supplier)) {
            throw new BusinessRuleException(ErrorCode.FIS_012, request.number()).at("number");
        }
    }

    boolean saleNumberTaken(UUID companyId, String series, String number) {
        return repository.existsNumber(companyId, OperationType.SALE, "55", series, number, "");
    }

    @Transactional
    TaxDocumentView cancel(UUID documentId, String reason) {
        var document = require(documentId);
        if (document.source() == Source.ISSUED) {
            throw new BusinessRuleException(ErrorCode.FIS_014);
        }
        return cancel(document, reason).view(true);
    }

    TaxDocument cancel(TaxDocument document, String reason) {
        requireCancellable(document);
        document.cancel(reason, calendar.now());
        events.publishEvent(document.cancelledEvent());
        return document;
    }

    void requireCancellable(TaxDocument document) {
        periods.requireOpen(document.companyId(), document.period());
        if (document.creditPeriod() != null) {
            periods.requireOpen(document.companyId(), document.creditPeriod());
        }
    }

    /** Confirma o crédito de várias compras de uma vez, todas no mesmo mês. */
    @Transactional
    List<TaxDocumentView> confirmCredits(UUID companyId, YearMonth period, Set<UUID> documentIds) {
        companies.require(companyId);
        if (period.isAfter(YearMonth.from(calendar.today()))) {
            throw new BusinessRuleException(ErrorCode.APU_005, period.toString(), day(period.plusMonths(1).atDay(1))).at("period");
        }
        periods.requireOpen(companyId, period);
        var documents = repository.findByCompanyIdAndIdIn(companyId, documentIds);
        if (documents.size() != documentIds.size()) {
            var found = documents.stream().map(TaxDocument::id).toList();
            throw new ResourceNotFoundException(ErrorCode.FIS_001,
                documentIds.stream().filter(id -> !found.contains(id)).findFirst().orElseThrow());
        }
        LocalDate on = calendar.postingDay(period);
        documents.forEach(d -> {
            d.confirmCredit(period, CreditSource.MANUAL, null, null);
            events.publishEvent(d.creditEvent(on, true));
        });
        return documents.stream().map(d -> d.view(false)).toList();
    }

    @Transactional
    TaxDocumentView undoCredit(UUID documentId) {
        var document = require(documentId);
        if (document.creditPeriod() == null) {
            throw new BusinessRuleException(ErrorCode.FIS_015, document.number());
        }
        periods.requireOpen(document.companyId(), document.creditPeriod());
        events.publishEvent(document.undoCredit(calendar.postingDay(document.creditPeriod())));
        return document.view(true);
    }

    @Transactional(readOnly = true)
    PageOf<TaxDocumentView> list(UUID companyId, YearMonth period, OperationType type, Status status, String search,
                                 int page, int size) {
        companies.require(companyId);
        return PageOf.of(repository.search(companyId, period.atDay(1),
            type == null ? List.of(OperationType.values()) : List.of(type),
            status == null ? List.of(Status.values()) : List.of(status),
            PageOf.like(search), PageRequest.of(page, size)), d -> d.view(false));
    }

    /** Compras com crédito esperando confirmação, da mais antiga para a mais nova. */
    @Transactional(readOnly = true)
    PageOf<TaxDocumentView> pendingCredits(UUID companyId, int page, int size) {
        companies.require(companyId);
        return PageOf.of(repository.findByCompanyIdInAndStatusAndCreditStatusOrderByIssuedAtAscIdAsc(List.of(companyId),
            Status.ACTIVE, CreditStatus.PENDING, PageRequest.of(page, size)), d -> d.view(false));
    }

    @Transactional(readOnly = true)
    TaxDocumentView find(UUID documentId) {
        return require(documentId).view(true);
    }

    TaxDocument require(UUID documentId) {
        return repository.findById(documentId)
            .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.FIS_001, documentId));
    }

    CalculationRequest buildRequest(UUID id, CompanyInfo company, NewTaxDocument request) {
        boolean informRates = request.taxDate().getYear() >= INFORMED_RATES_YEAR;
        TaxRateTable.Rates current = informRates ? rates.at(request.taxDate()) : null;
        var items = new ArrayList<CalculationRequest.Item>();
        for (int i = 0; i < request.items().size(); i++) {
            var item = request.items().get(i);
            items.add(new CalculationRequest.Item(
                i + 1, item.commodityCode(), item.serviceCode(), item.taxSituation(), item.taxClassification(),
                item.taxBase(), item.quantity(), item.unit(),
                informRates ? rates(item, current) : null));
        }
        return new CalculationRequest(
            id.toString().replace("-", ""),
            "1.0.0",
            request.issuedAt().with(request.taxDate()).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
            company.cityCode(),
            company.state(),
            List.copyOf(items));
    }

    private static CalculationRequest.NominalRates rates(NewTaxDocument.Item item, TaxRateTable.Rates current) {
        if (item.rates() != null) {
            var a = item.rates();
            return new CalculationRequest.NominalRates(a.cbs(), a.ibsState(), a.ibsCity());
        }
        return new CalculationRequest.NominalRates(current.cbs(), current.ibsState(), current.ibsCity());
    }

    private static String day(LocalDate day) {
        return DateTimeFormatter.ofPattern("dd/MM/yyyy").format(day);
    }
}
