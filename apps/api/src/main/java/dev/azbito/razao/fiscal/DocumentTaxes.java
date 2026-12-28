package dev.azbito.razao.fiscal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Totais de um documento fiscal, em reais com 2 casas.
 *
 * @param operationAmount soma do valor dos itens (sem os tributos "por fora")
 * @param cbs           Contribuição sobre Bens e Serviços (federal)
 * @param ibsState         parcela estadual do IBS
 * @param ibsCity  parcela municipal do IBS
 * @param selectiveTax Imposto Seletivo (não gera crédito)
 */
public record DocumentTaxes(
    BigDecimal operationAmount,
    BigDecimal cbs,
    BigDecimal ibsState,
    BigDecimal ibsCity,
    BigDecimal selectiveTax) {

    public static final DocumentTaxes ZERO = new DocumentTaxes(
        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

    public DocumentTaxes {
        operationAmount = money(operationAmount);
        cbs = money(cbs);
        ibsState = money(ibsState);
        ibsCity = money(ibsCity);
        selectiveTax = money(selectiveTax);
    }

    public BigDecimal ibs() {
        return ibsState.add(ibsCity);
    }

    /** Valor total do documento: operação + IS + CBS + IBS. */
    public BigDecimal totalAmount() {
        return operationAmount.add(selectiveTax).add(cbs).add(ibs());
    }

    private static BigDecimal money(BigDecimal v) {
        return Objects.requireNonNullElse(v, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_EVEN);
    }
}
