package dev.azbito.razao.fiscal.internal;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.fiscal.CalculatedTaxes;
import dev.azbito.razao.fiscal.IssuedInvoice;
import dev.azbito.razao.fiscal.OperationType;
import dev.azbito.razao.fiscal.TaxDocumentService;
import dev.azbito.razao.fiscal.TaxableItem;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResult;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResult.CalculatedItem;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResult.Reduction;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class DefaultTaxDocumentService implements TaxDocumentService {

    private final TaxDocumentRegistry registry;
    private final DocumentImport imports;
    private final SimplifiedTax simplified;
    private final CompanyDirectory companies;

    DefaultTaxDocumentService(TaxDocumentRegistry registry, DocumentImport imports, SimplifiedTax simplified,
                              CompanyDirectory companies) {
        this.registry = registry;
        this.imports = imports;
        this.simplified = simplified;
        this.companies = companies;
    }

    @Override
    public CalculatedTaxes calculate(UUID companyId, OffsetDateTime issuedAt, List<TaxableItem> items) {
        var request = document(null, null, "0", issuedAt, items);
        return toPublic(registry.calculate(companyId, request));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID registerIssuedSale(UUID companyId, IssuedInvoice invoice) {
        var request = document(invoice.accessKey(), invoice.series(), invoice.number(), invoice.issuedAt(), invoice.items());
        return registry.registerCalculated(companies.require(companyId), request, invoice.counterparty(),
            TaxDocument.Source.ISSUED, invoice.amounts(), toInternal(invoice.taxes())).id();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID registerIssuedServiceInvoice(UUID companyId, String authorizedXml, @Nullable String activityCode) {
        return imports.registerIssued(companyId, authorizedXml, activityCode).id();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BigDecimal> simplifiedRate(UUID companyId, YearMonth period, String activityCode) {
        return simplified.totalRate(companies.require(companyId), period, activityCode);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean saleNumberTaken(UUID companyId, String series, String number) {
        return registry.saleNumberTaken(companyId, series, number);
    }

    @Override
    @Transactional(readOnly = true)
    public void requireCancellable(UUID documentId) {
        registry.requireCancellable(registry.require(documentId));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelIssued(UUID documentId, String reason) {
        registry.cancel(registry.require(documentId), reason);
    }

    /** ICMS, ISS, PIS e COFINS já saíram da base em {@code taxBase}; aqui vão juntos, como um valor só. */
    private static NewTaxDocument document(String key, String series, String number, OffsetDateTime issuedAt,
                                           List<TaxableItem> items) {
        return new NewTaxDocument(OperationType.SALE, "55", key, number, issuedAt, items.stream()
            .map(i -> new NewTaxDocument.Item(i.description(), i.commodityCode(), i.serviceCode(), null, i.taxSituation(),
                i.taxClassification(),
                i.quantity(), i.unit(), i.amount(), null, i.amount().subtract(i.taxBase()), null, null, null, i.activityCode()))
            .toList(), series, null, null, null, null, null, null, false);
    }

    static CalculatedTaxes toPublic(CalculationResult r) {
        return new CalculatedTaxes(r.items().stream()
            .map(i -> new CalculatedTaxes.Item(i.number(), i.taxSituation(), i.taxClassification(), i.taxBase(),
                portion(i.cbsRate(), i.cbs(), i.cbsReduction()),
                portion(i.ibsStateRate(), i.ibsState(), i.ibsStateReduction()),
                portion(i.ibsCityRate(), i.ibsCity(), i.ibsCityReduction()),
                i.selectiveTax(), i.calculationNote()))
            .toList(), r.totals(), r.simulated());
    }

    static CalculationResult toInternal(CalculatedTaxes t) {
        return new CalculationResult(t.items().stream()
            .map(i -> new CalculatedItem(i.number(), i.taxSituation(), i.taxClassification(), i.taxBase(),
                i.cbs().effectiveRate(), i.cbs().amount(),
                i.ibsState().effectiveRate(), i.ibsState().amount(),
                i.ibsCity().effectiveRate(), i.ibsCity().amount(),
                i.selectiveTax(), i.calculationNote(),
                reduction(i.cbs()), reduction(i.ibsState()), reduction(i.ibsCity())))
            .toList(), t.totals(), t.simulated());
    }

    private static CalculatedTaxes.Portion portion(BigDecimal effective, BigDecimal amount, Reduction r) {
        return r == null
            ? new CalculatedTaxes.Portion(effective, null, effective, amount)
            : new CalculatedTaxes.Portion(r.nominalRate(), r.percentage(), effective, amount);
    }

    private static Reduction reduction(CalculatedTaxes.Portion p) {
        return p.reductionPercentage() == null ? null : new Reduction(p.nominalRate(), p.reductionPercentage());
    }
}
