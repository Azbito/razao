package dev.azbito.razao.taxperiod.internal;

import java.math.BigDecimal;

import dev.azbito.razao.fiscal.TaxTotals;

/**
 * Conta da apuração de um mês. CBS e IBS são não cumulativos: o crédito das compras abate o débito
 * das vendas, e o que sobra passa para o mês seguinte. O Imposto Seletivo não gera crédito.
 * <p>
 * No período de teste ({@code collected} falso) não há o que recolher nem o que transportar.
 *
 * @param carriedCbs crédito que veio dos meses anteriores
 */
record TaxBalance(boolean collected, int documents, BigDecimal debitCbs, BigDecimal creditCbs, BigDecimal carriedCbs,
                  BigDecimal debitIbs, BigDecimal creditIbs, BigDecimal carriedIbs, BigDecimal selectiveTax) {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    static TaxBalance of(TaxTotals.Totals t, boolean collected, BigDecimal carriedCbs, BigDecimal carriedIbs) {
        return new TaxBalance(collected, t.documents(), t.debitCbs(), t.creditCbs(), collected ? carriedCbs : ZERO,
            t.debitIbs(), t.creditIbs(), collected ? carriedIbs : ZERO, t.selectiveTax());
    }

    BigDecimal payableCbs() {
        return collected ? debitCbs.subtract(creditCbs).subtract(carriedCbs).max(ZERO) : ZERO;
    }

    BigDecimal payableIbs() {
        return collected ? debitIbs.subtract(creditIbs).subtract(carriedIbs).max(ZERO) : ZERO;
    }

    BigDecimal leftCbs() {
        return collected ? creditCbs.add(carriedCbs).subtract(debitCbs).max(ZERO) : ZERO;
    }

    BigDecimal leftIbs() {
        return collected ? creditIbs.add(carriedIbs).subtract(debitIbs).max(ZERO) : ZERO;
    }
}
