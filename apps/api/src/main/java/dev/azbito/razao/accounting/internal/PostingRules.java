package dev.azbito.razao.accounting.internal;

import static dev.azbito.razao.accounting.internal.ChartOfAccounts.*;
import static dev.azbito.razao.accounting.internal.EntryLine.credit;
import static dev.azbito.razao.accounting.internal.EntryLine.debit;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.companies.Regime;
import dev.azbito.razao.fiscal.PurchaseCreditChanged;
import dev.azbito.razao.fiscal.TaxDocumentRegistered;
import dev.azbito.razao.taxperiod.TaxPeriodClosed;

/**
 * Regras de contabilização automática. Funções puras, testadas sem Spring.
 * <p>
 * Clientes e fornecedores recebem o total da nota menos o que é retido na fonte. CBS e IBS são cobrados "por fora" e só
 * viram passivo ou crédito quando já são devidos: no período de teste aparecem no documento e não no
 * razão. ICMS, ISS, PIS e COFINS estão dentro do preço: na venda são dedução da receita; na compra,
 * crédito ou custo, conforme o regime da empresa. O ISS da compra é sempre custo.
 */
final class PostingRules {

    private PostingRules() {
    }

    static List<EntryLine> document(TaxDocumentRegistered e, CompanyInfo company) {
        return switch (e.type()) {
            case SALE -> sale(e, company);
            case PURCHASE -> purchase(e, company);
        };
    }

    private static List<EntryLine> sale(TaxDocumentRegistered e, CompanyInfo company) {
        var t = e.totals();
        var a = e.amounts();
        var lines = new ArrayList<EntryLine>();
        BigDecimal revenue = a.total().subtract(a.ipi()).subtract(a.icmsSt());
        lines.add(debit(RECEIVABLES, a.payable()));
        lines.add(debit(FEDERAL_WITHHELD_RECOVERABLE, a.federalWithheld()));
        if (e.taxesDue()) {
            revenue = revenue.subtract(t.selectiveTax()).subtract(t.cbs()).subtract(t.ibs());
            lines.add(credit(SELECTIVE_TAX_PAYABLE, t.selectiveTax()));
            lines.add(credit(CBS_PAYABLE, t.cbs()));
            lines.add(credit(IBS_PAYABLE, t.ibs()));
        }
        lines.add(credit(e.service() ? SERVICE_REVENUE : GROSS_REVENUE, revenue));
        lines.add(credit(IPI_PAYABLE, a.ipi()));
        lines.add(credit(ICMS_ST_PAYABLE, a.icmsSt()));
        // O ISS retido já foi pago pelo cliente: é dedução da receita e não deixa nada a recolher.
        BigDecimal issDue = company.regime() == Regime.REGULAR ? a.iss().subtract(a.issWithheld()) : BigDecimal.ZERO;
        lines.add(debit(ISS_ON_SERVICES, issDue.add(a.issWithheld())));
        lines.add(credit(ISS_PAYABLE, issDue));
        // No Simples estes tributos vão na guia única, lançada no fechamento do mês.
        if (company.regime() == Regime.REGULAR) {
            lines.add(debit(ICMS_ON_SALES, a.icms()));
            lines.add(credit(ICMS_PAYABLE, a.icms()));
            lines.add(debit(PIS_ON_SALES, a.pis()));
            lines.add(credit(PIS_PAYABLE, a.pis()));
            lines.add(debit(COFINS_ON_SALES, a.cofins()));
            lines.add(credit(COFINS_PAYABLE, a.cofins()));
        }
        return withoutZeros(lines);
    }

    private static List<EntryLine> purchase(TaxDocumentRegistered e, CompanyInfo company) {
        var t = e.totals();
        var a = e.amounts();
        boolean regular = company.regime() == Regime.REGULAR;
        var credits = new ArrayList<EntryLine>();
        if (e.creditPending()) {
            credits.add(debit(CBS_PENDING_CREDIT, t.cbs()));
            credits.add(debit(IBS_PENDING_CREDIT, t.ibs()));
        }
        if (regular && company.recoversIcms()) {
            credits.add(debit(ICMS_RECOVERABLE, a.icms()));
        }
        if (regular && company.recoversPisCofins()) {
            credits.add(debit(PIS_RECOVERABLE, a.pis()));
            credits.add(debit(COFINS_RECOVERABLE, a.cofins()));
        }
        BigDecimal recoverable = credits.stream().map(EntryLine::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        // O que não vira crédito, inclusive o Imposto Seletivo, faz parte do custo.
        var lines = new ArrayList<EntryLine>();
        lines.add(debit(e.service() ? THIRD_PARTY_SERVICES : INVENTORY, a.total().subtract(recoverable)));
        lines.addAll(credits);
        lines.add(credit(SUPPLIERS, a.payable()));
        lines.add(credit(ISS_WITHHELD_PAYABLE, a.issWithheld()));
        lines.add(credit(FEDERAL_WITHHELD_PAYABLE, a.federalWithheld()));
        return withoutZeros(lines);
    }

    /** Crédito confirmado sai de "a apropriar" e passa a valer; desfeito, volta. */
    static List<EntryLine> purchaseCredit(PurchaseCreditChanged e) {
        return withoutZeros(List.of(
            debit(CBS_RECOVERABLE, e.cbs()),
            credit(CBS_PENDING_CREDIT, e.cbs()),
            debit(IBS_RECOVERABLE, e.ibs()),
            credit(IBS_PENDING_CREDIT, e.ibs())));
    }

    /**
     * Fechamento do mês, um lançamento por estabelecimento. As filiais passam seus saldos para a matriz
     * pela conta corrente, e a matriz compensa o débito com o crédito. Mês de teste não gera nada.
     */
    static Map<TaxPeriodClosed.CompanyShare, List<EntryLine>> closing(TaxPeriodClosed a) {
        var entries = new LinkedHashMap<TaxPeriodClosed.CompanyShare, List<EntryLine>>();
        if (!a.collected()) {
            return entries;
        }
        TaxPeriodClosed.CompanyShare headOffice = null;
        var headOfficeLines = new ArrayList<EntryLine>();
        for (var share : a.companies()) {
            if (share.companyId().equals(a.companyId())) {
                headOffice = share;
                continue;
            }
            var transfer = transfer(share);
            if (!transfer.isEmpty()) {
                entries.put(share, transfer);
                transfer.forEach(p -> headOfficeLines.add(new EntryLine(p.account(), p.side().reversed(), p.amount())));
            }
        }
        headOfficeLines.add(debit(CBS_PAYABLE, a.cbsOffset()));
        headOfficeLines.add(credit(CBS_RECOVERABLE, a.cbsOffset()));
        headOfficeLines.add(debit(IBS_PAYABLE, a.ibsOffset()));
        headOfficeLines.add(credit(IBS_RECOVERABLE, a.ibsOffset()));
        var lines = withoutZeros(headOfficeLines);
        if (!lines.isEmpty()) {
            entries.put(headOffice, lines);
        }
        return entries;
    }

    /** Guia única do Simples: dedução da receita e obrigação do mês. */
    static List<EntryLine> simplifiedTax(TaxPeriodClosed.CompanyShare share) {
        return withoutZeros(List.of(
            debit(SIMPLIFIED_ON_SALES, share.simplifiedTax()),
            credit(SIMPLIFIED_PAYABLE, share.simplifiedTax())));
    }

    private static List<EntryLine> transfer(TaxPeriodClosed.CompanyShare p) {
        BigDecimal debits = p.debitCbs().add(p.debitIbs()).add(p.selectiveTax());
        BigDecimal credits = p.creditCbs().add(p.creditIbs());
        return withoutZeros(List.of(
            debit(CBS_PAYABLE, p.debitCbs()),
            debit(IBS_PAYABLE, p.debitIbs()),
            debit(SELECTIVE_TAX_PAYABLE, p.selectiveTax()),
            credit(CBS_RECOVERABLE, p.creditCbs()),
            credit(IBS_RECOVERABLE, p.creditIbs()),
            debit(BRANCH_CLEARING, credits.subtract(debits).max(BigDecimal.ZERO)),
            credit(BRANCH_CLEARING, debits.subtract(credits).max(BigDecimal.ZERO))));
    }

    private static List<EntryLine> withoutZeros(List<EntryLine> lines) {
        return lines.stream().filter(p -> !p.zero()).toList();
    }
}
