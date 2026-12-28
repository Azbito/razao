package dev.azbito.razao.accounting.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.companies.Regime;
import dev.azbito.razao.fiscal.Counterparty;
import dev.azbito.razao.fiscal.DocumentAmounts;
import dev.azbito.razao.fiscal.DocumentTaxes;
import dev.azbito.razao.fiscal.OperationType;
import dev.azbito.razao.fiscal.PurchaseCreditChanged;
import dev.azbito.razao.fiscal.TaxDocumentRegistered;
import dev.azbito.razao.taxperiod.TaxPeriodClosed;
import org.junit.jupiter.api.Test;

class PostingRulesTest {

    private static final UUID ID = UUID.randomUUID();
    private static final DocumentTaxes TOTALS = new DocumentTaxes(
        new BigDecimal("1000.00"), new BigDecimal("81.48"), new BigDecimal("0.39"), new BigDecimal("0.39"),
        new BigDecimal("30.00"));
    /** 1000 de mercadoria (com 180 de ICMS, 6,50 de PIS e 30 de COFINS dentro) + IS, CBS e IBS + 50 de IPI + 20 de ST. */
    private static final DocumentAmounts COLLECTED = amounts("1182.26");
    private static final DocumentAmounts TEST_PERIOD = amounts("1070.00");

    @Test
    void saleSplitsRevenueTaxesAndDeductions() {
        var lines = PostingRules.document(document(OperationType.SALE, COLLECTED, true), company(Regime.REGULAR, true, false));

        assertThat(debit(lines, ChartOfAccounts.RECEIVABLES)).isEqualByComparingTo("1182.26");
        assertThat(credit(lines, ChartOfAccounts.GROSS_REVENUE)).isEqualByComparingTo("1000.00");
        assertThat(credit(lines, ChartOfAccounts.CBS_PAYABLE)).isEqualByComparingTo("81.48");
        assertThat(credit(lines, ChartOfAccounts.IBS_PAYABLE)).isEqualByComparingTo("0.78");
        assertThat(credit(lines, ChartOfAccounts.SELECTIVE_TAX_PAYABLE)).isEqualByComparingTo("30.00");
        assertThat(credit(lines, ChartOfAccounts.IPI_PAYABLE)).isEqualByComparingTo("50.00");
        assertThat(credit(lines, ChartOfAccounts.ICMS_ST_PAYABLE)).isEqualByComparingTo("20.00");
        assertThat(debit(lines, ChartOfAccounts.ICMS_ON_SALES)).isEqualByComparingTo("180.00");
        assertThat(credit(lines, ChartOfAccounts.ICMS_PAYABLE)).isEqualByComparingTo("180.00");
        assertThat(credit(lines, ChartOfAccounts.COFINS_PAYABLE)).isEqualByComparingTo("30.00");
        JournalEntry.validate(lines);
    }

    @Test
    void reformTaxesAreNotALiabilityInTheTestPeriod() {
        var lines = PostingRules.document(document(OperationType.SALE, TEST_PERIOD, false), company(Regime.REGULAR, true, false));

        assertThat(credit(lines, ChartOfAccounts.GROSS_REVENUE)).isEqualByComparingTo("1000.00");
        assertThat(credit(lines, ChartOfAccounts.CBS_PAYABLE)).isZero();
        assertThat(credit(lines, ChartOfAccounts.SELECTIVE_TAX_PAYABLE)).isZero();
        JournalEntry.validate(lines);
    }

    @Test
    void simplifiedSaleDoesNotSplitTaxes() {
        var lines = PostingRules.document(document(OperationType.SALE, TEST_PERIOD, false), company(Regime.SIMPLIFIED, false, false));

        assertThat(debit(lines, ChartOfAccounts.ICMS_ON_SALES)).isZero();
        assertThat(credit(lines, ChartOfAccounts.GROSS_REVENUE)).isEqualByComparingTo("1000.00");
        JournalEntry.validate(lines);
    }

    /** Serviço de 1000 com 50 de ISS, CBS e IBS por fora; o cliente retém o ISS e 60 de tributos federais. */
    @Test
    void theServiceSalePostsTheIssAndWhatTheCustomerWithheld() {
        var regular = company(Regime.REGULAR, false, false);
        var lines = PostingRules.document(service(OperationType.SALE, "50.00", "0"), regular);
        assertThat(credit(lines, ChartOfAccounts.SERVICE_REVENUE)).isEqualByComparingTo("1000.00");
        assertThat(debit(lines, ChartOfAccounts.ISS_ON_SERVICES)).isEqualByComparingTo("50.00");
        assertThat(credit(lines, ChartOfAccounts.ISS_PAYABLE)).isEqualByComparingTo("50.00");
        JournalEntry.validate(lines);

        var withheld = PostingRules.document(service(OperationType.SALE, "50.00", "60.00"), regular);
        assertThat(debit(withheld, ChartOfAccounts.RECEIVABLES)).isEqualByComparingTo("971.87"); // 1081,87 - 50 - 60
        assertThat(debit(withheld, ChartOfAccounts.FEDERAL_WITHHELD_RECOVERABLE)).isEqualByComparingTo("60.00");
        assertThat(debit(withheld, ChartOfAccounts.ISS_ON_SERVICES)).isEqualByComparingTo("50.00");
        assertThat(credit(withheld, ChartOfAccounts.ISS_PAYABLE)).as("quem recolhe é o cliente").isZero();
        JournalEntry.validate(withheld);
    }

    /** No Simples o ISS vai na guia única; só o que o cliente reteve já sai aqui. */
    @Test
    void theSimplesServiceSalePostsOnlyTheWithheldIss() {
        var simplified = company(Regime.SIMPLIFIED, false, false);
        var plain = PostingRules.document(service(OperationType.SALE, "50.00", "0"), simplified);
        assertThat(debit(plain, ChartOfAccounts.ISS_ON_SERVICES)).isZero();
        assertThat(credit(plain, ChartOfAccounts.ISS_PAYABLE)).isZero();
        var withheld = PostingRules.document(service(OperationType.SALE, "50.00", "60.00"), simplified);
        assertThat(debit(withheld, ChartOfAccounts.ISS_ON_SERVICES)).isEqualByComparingTo("50.00");
        assertThat(credit(withheld, ChartOfAccounts.ISS_PAYABLE)).isZero();
        JournalEntry.validate(withheld);
    }

    /** Quem contrata deve menos ao prestador e assume o que reteve. O ISS é custo, não crédito. */
    @Test
    void theServicePurchaseOwesWhatItWithheld() {
        var lines = PostingRules.document(service(OperationType.PURCHASE, "50.00", "60.00"), company(Regime.REGULAR, true, true));
        assertThat(debit(lines, ChartOfAccounts.THIRD_PARTY_SERVICES)).isEqualByComparingTo("1000.00");
        assertThat(debit(lines, ChartOfAccounts.INVENTORY)).isZero();
        assertThat(credit(lines, ChartOfAccounts.SUPPLIERS)).isEqualByComparingTo("971.87");
        assertThat(credit(lines, ChartOfAccounts.ISS_WITHHELD_PAYABLE)).isEqualByComparingTo("50.00");
        assertThat(credit(lines, ChartOfAccounts.FEDERAL_WITHHELD_PAYABLE)).isEqualByComparingTo("60.00");
        JournalEntry.validate(lines);
    }

    @Test
    void purchaseCreditStartsPendingAndTheRestIsCost() {
        var presumedProfit = PostingRules.document(document(OperationType.PURCHASE, COLLECTED, true), company(Regime.REGULAR, true, false));
        assertThat(credit(presumedProfit, ChartOfAccounts.SUPPLIERS)).isEqualByComparingTo("1182.26");
        assertThat(debit(presumedProfit, ChartOfAccounts.CBS_PENDING_CREDIT)).isEqualByComparingTo("81.48");
        assertThat(debit(presumedProfit, ChartOfAccounts.CBS_RECOVERABLE)).as("só depois de confirmado").isZero();
        assertThat(debit(presumedProfit, ChartOfAccounts.ICMS_RECOVERABLE)).isEqualByComparingTo("180.00");
        assertThat(debit(presumedProfit, ChartOfAccounts.PIS_RECOVERABLE)).as("lucro presumido não recupera").isZero();
        // 1182,26 menos ICMS, CBS e IBS: IPI, ST e Imposto Seletivo ficam no custo.
        assertThat(debit(presumedProfit, ChartOfAccounts.INVENTORY)).isEqualByComparingTo("920.00");
        JournalEntry.validate(presumedProfit);

        var real = PostingRules.document(document(OperationType.PURCHASE, COLLECTED, true), company(Regime.REGULAR, true, true));
        assertThat(debit(real, ChartOfAccounts.COFINS_RECOVERABLE)).isEqualByComparingTo("30.00");
        assertThat(debit(real, ChartOfAccounts.INVENTORY)).isEqualByComparingTo("883.50");
    }

    @Test
    void confirmationMovesFromPendingToRecoverable() {
        var lines = PostingRules.purchaseCredit(new PurchaseCreditChanged(ID, ID, ID, ID, "1", LocalDate.of(2027, 3, 31),
            new BigDecimal("81.48"), new BigDecimal("0.78"), true));
        assertThat(debit(lines, ChartOfAccounts.CBS_RECOVERABLE)).isEqualByComparingTo("81.48");
        assertThat(credit(lines, ChartOfAccounts.IBS_PENDING_CREDIT)).isEqualByComparingTo("0.78");
        JournalEntry.validate(lines);
    }

    @Test
    void closingOffsetsOnlyExistingCredit() {
        var closed = closed(true, List.of(part(ID, "100.00", "30.00", "10.00", "15.00")));

        var lines = PostingRules.closing(closed).values().iterator().next();

        assertThat(debit(lines, ChartOfAccounts.CBS_PAYABLE)).isEqualByComparingTo("30.00");
        assertThat(debit(lines, ChartOfAccounts.IBS_PAYABLE)).isEqualByComparingTo("10.00");
        JournalEntry.validate(lines);
    }

    @Test
    void branchPassesBalancesToTheHeadOffice() {
        UUID branch = UUID.randomUUID();
        var entries = PostingRules.closing(closed(true, List.of(
            part(ID, "100.00", "0", "10.00", "0"), part(branch, "0", "30.00", "0", "15.00"))));

        assertThat(entries).hasSize(2);
        entries.values().forEach(JournalEntry::validate);
        var branchLines = entries.entrySet().stream().filter(e -> e.getKey().companyId().equals(branch)).findFirst().orElseThrow().getValue();
        assertThat(credit(branchLines, ChartOfAccounts.CBS_RECOVERABLE)).isEqualByComparingTo("30.00");
        assertThat(debit(branchLines, ChartOfAccounts.BRANCH_CLEARING)).isEqualByComparingTo("45.00");
    }

    @Test
    void testMonthAndEmptyMonthPostNothing() {
        assertThat(PostingRules.closing(closed(false, List.of(part(ID, "9.00", "5.00", "1.00", "1.00"))))).isEmpty();
        var empty = new TaxPeriodClosed(ID, ID, ID, YearMonth.of(2027, 3), v("0"), v("0"), v("0"), v("0"), v("0"), v("0"), v("0"),
            v("0"), v("0"), true, List.of(part(ID, "0", "0", "0", "0")));
        assertThat(PostingRules.closing(empty)).isEmpty();
    }

    @Test
    void simplifiedGuideIsARevenueDeduction() {
        var part = new TaxPeriodClosed.CompanyShare(UUID.randomUUID(), ID, v("0"), v("0"), v("0"), v("0"), v("0"), v("73.00"));
        var lines = PostingRules.simplifiedTax(part);
        JournalEntry.validate(lines);
        assertThat(debit(lines, ChartOfAccounts.SIMPLIFIED_ON_SALES)).isEqualByComparingTo("73.00");
        assertThat(credit(lines, ChartOfAccounts.SIMPLIFIED_PAYABLE)).isEqualByComparingTo("73.00");
        assertThat(PostingRules.simplifiedTax(part(ID, "1", "0", "1", "0"))).isEmpty();
    }

    /** Débito de 100 de CBS com crédito de 30, e 10 de IBS com crédito de 15. */
    private static TaxPeriodClosed closed(boolean collected, List<TaxPeriodClosed.CompanyShare> shares) {
        return new TaxPeriodClosed(ID, ID, ID, YearMonth.of(2027, 3), v("100.00"), v("30.00"), v("10.00"), v("15.00"), v("0"),
            v("70.00"), v("0"), v("0"), v("5.00"), collected, shares);
    }

    private static TaxPeriodClosed.CompanyShare part(UUID company, String debitCbs, String creditCbs, String debitIbs, String creditIbs) {
        return new TaxPeriodClosed.CompanyShare(UUID.randomUUID(), company, v(debitCbs), v(creditCbs), v(debitIbs), v(creditIbs), v("0"),
            v("0"));
    }

    private static TaxDocumentRegistered document(OperationType type, DocumentAmounts amounts, boolean collected) {
        return new TaxDocumentRegistered(ID, ID, ID, type, "1", LocalDate.of(2027, 3, 10), YearMonth.of(2027, 3), TOTALS, true,
            LocalDate.of(2027, 3, 10), amounts, new Counterparty("12345678000195", "Fornecedor"), collected,
            collected && type == OperationType.PURCHASE, false);
    }

    /** @param federal tributos federais retidos; com eles, o ISS também é retido */
    private static TaxDocumentRegistered service(OperationType type, String iss, String federal) {
        var taxes = new DocumentTaxes(v("1000.00"), v("81.48"), v("0.20"), v("0.19"), v("0"));
        boolean withheld = !"0".equals(federal);
        var amounts = new DocumentAmounts(v("1081.87"), null, null, null, null, null, v(iss), withheld ? v(iss) : null, v(federal));
        return new TaxDocumentRegistered(ID, ID, ID, type, "1", LocalDate.of(2027, 3, 10), YearMonth.of(2027, 3), taxes, true,
            LocalDate.of(2027, 3, 10), amounts, new Counterparty("12345678000195", "Escritório"), true, type == OperationType.PURCHASE, true);
    }

    private static CompanyInfo company(Regime regime, boolean icms, boolean pisCofins) {
        return new CompanyInfo(ID, ID, "11222333000181", "Mercadinho Tatuí", "SP", 3554003, regime, false, icms, pisCofins);
    }

    private static DocumentAmounts amounts(String total) {
        return DocumentAmounts.ofGoods(v(total), v("180.00"), v("6.50"), v("30.00"), v("50.00"), v("20.00"));
    }

    private static BigDecimal v(String amount) {
        return new BigDecimal(amount);
    }

    private static BigDecimal debit(List<EntryLine> lines, String account) {
        return sum(lines, account, EntrySide.D);
    }

    private static BigDecimal credit(List<EntryLine> lines, String account) {
        return sum(lines, account, EntrySide.C);
    }

    private static BigDecimal sum(List<EntryLine> lines, String account, EntrySide type) {
        return lines.stream().filter(p -> p.account().equals(account) && p.side() == type).map(EntryLine::amount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
