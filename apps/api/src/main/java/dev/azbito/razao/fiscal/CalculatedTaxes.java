package dev.azbito.razao.fiscal;

import java.math.BigDecimal;
import java.util.List;
import java.util.NoSuchElementException;

/** CBS, IBS e IS calculados pela calculadora da Receita, item a item, com os totais. */
public record CalculatedTaxes(List<Item> items, DocumentTaxes totals, boolean simulated) {

    public Item item(int number) {
        return items.stream().filter(i -> i.number() == number).findFirst()
            .orElseThrow(() -> new NoSuchElementException("Item " + number + " sem cálculo"));
    }

    public record Item(
        int number,
        String taxSituation,
        String taxClassification,
        BigDecimal taxBase,
        Portion cbs,
        Portion ibsState,
        Portion ibsCity,
        BigDecimal selectiveTax,
        String calculationNote) {
    }

    /**
     * @param reductionPercentage nulo quando não há redução; aí a nominal é igual à efetiva
     */
    public record Portion(BigDecimal nominalRate, BigDecimal reductionPercentage, BigDecimal effectiveRate,
                          BigDecimal amount) {
    }
}
