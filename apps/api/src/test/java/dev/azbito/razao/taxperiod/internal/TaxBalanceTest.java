package dev.azbito.razao.taxperiod.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.YearMonth;

import dev.azbito.razao.fiscal.TaxTotals;
import org.junit.jupiter.api.Test;

class TaxBalanceTest {

    private static TaxTotals.Totals totals(String debitCbs, String creditCbs, String debitIbs, String creditIbs, String selective) {
        return new TaxTotals.Totals(null, YearMonth.of(2027, 3), 2, new BigDecimal(debitCbs), new BigDecimal(creditCbs),
            new BigDecimal(debitIbs), new BigDecimal(creditIbs), new BigDecimal(selective), BigDecimal.ZERO);
    }

    @Test
    void debitMinusCreditIsPayable() {
        var b = TaxBalance.of(totals("104.00", "44.00", "1.00", "0.50", "30.00"), true, BigDecimal.ZERO, BigDecimal.ZERO);

        assertThat(b.payableCbs()).isEqualByComparingTo("60.00");
        assertThat(b.payableIbs()).isEqualByComparingTo("0.50");
        assertThat(b.leftCbs()).isEqualByComparingTo("0");
        assertThat(b.selectiveTax()).as("o Imposto Seletivo não se compensa").isEqualByComparingTo("30.00");
    }

    @Test
    void carriedCreditIsUsedBeforePaying() {
        var b = TaxBalance.of(totals("50.00", "45.00", "0", "0", "0"), true, new BigDecimal("10.00"), BigDecimal.ZERO);

        assertThat(b.payableCbs()).isEqualByComparingTo("0");
        assertThat(b.leftCbs()).isEqualByComparingTo("5.00");
    }

    @Test
    void cbsCreditDoesNotPayIbs() {
        var b = TaxBalance.of(totals("0", "100.00", "8.00", "0", "0"), true, BigDecimal.ZERO, BigDecimal.ZERO);

        assertThat(b.payableIbs()).isEqualByComparingTo("8.00");
        assertThat(b.leftCbs()).isEqualByComparingTo("100.00");
    }

    @Test
    void testPeriodOwesAndCarriesNothing() {
        var b = TaxBalance.of(totals("9.00", "20.00", "1.00", "0", "0"), false, new BigDecimal("5.00"), BigDecimal.ZERO);

        assertThat(b.debitCbs()).as("continua visível").isEqualByComparingTo("9.00");
        assertThat(b.payableIbs()).isEqualByComparingTo("0");
        assertThat(b.leftCbs()).isEqualByComparingTo("0");
        assertThat(b.carriedCbs()).isEqualByComparingTo("0");
    }
}
