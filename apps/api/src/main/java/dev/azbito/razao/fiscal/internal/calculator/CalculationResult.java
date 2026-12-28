package dev.azbito.razao.fiscal.internal.calculator;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import dev.azbito.razao.fiscal.DocumentTaxes;

/** Resultado da calculadora já convertido para o modelo do sistema. */
public record CalculationResult(List<CalculatedItem> items, DocumentTaxes totals, boolean simulated) {

    public Optional<CalculatedItem> item(int number) {
        return items.stream().filter(i -> i.number() == number).findFirst();
    }

    /** Alíquotas em percentual, já com redução aplicada (alíquota efetiva). */
    public record CalculatedItem(
        int number,
        String taxSituation,
        String taxClassification,
        BigDecimal taxBase,
        BigDecimal cbsRate,
        BigDecimal cbs,
        BigDecimal ibsStateRate,
        BigDecimal ibsState,
        BigDecimal ibsCityRate,
        BigDecimal ibsCity,
        BigDecimal selectiveTax,
        String calculationNote,
        Reduction cbsReduction,
        Reduction ibsStateReduction,
        Reduction ibsCityReduction) {
    }

    /**
     * Grupo gRed: a NF-e informa a alíquota nominal, o percentual de redução e a efetiva.
     * Nulo quando não há redução.
     */
    public record Reduction(BigDecimal nominalRate, BigDecimal percentage) {
    }
}
