package dev.azbito.razao.fiscal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Valores do documento que não vêm da calculadora.
 *
 * @param total   valor total da nota, antes do que o cliente retém na fonte
 * @param icms    ICMS destacado, já dentro do preço
 * @param pis     PIS destacado, já dentro do preço
 * @param cofins  COFINS destacada, já dentro do preço
 * @param ipi     IPI, somado ao preço
 * @param icmsSt  ICMS de substituição tributária, somado ao preço
 * @param iss     ISS do serviço, já dentro do preço
 * @param issWithheld     parte do ISS que o cliente desconta do pagamento e recolhe à prefeitura
 * @param federalWithheld tributos federais que o cliente desconta do pagamento (IRRF, INSS, CSLL, PIS e COFINS)
 */
public record DocumentAmounts(BigDecimal total, BigDecimal icms, BigDecimal pis, BigDecimal cofins, BigDecimal ipi,
                              BigDecimal icmsSt, BigDecimal iss, BigDecimal issWithheld, BigDecimal federalWithheld) {

    public DocumentAmounts {
        total = money(total);
        icms = money(icms);
        pis = money(pis);
        cofins = money(cofins);
        ipi = money(ipi);
        icmsSt = money(icmsSt);
        iss = money(iss);
        issWithheld = money(issWithheld);
        federalWithheld = money(federalWithheld);
    }

    public static DocumentAmounts of(BigDecimal total) {
        return new DocumentAmounts(total, null, null, null, null, null, null, null, null);
    }

    /** Nota de mercadoria: sem ISS nem retenção na fonte. */
    public static DocumentAmounts ofGoods(BigDecimal total, BigDecimal icms, BigDecimal pis, BigDecimal cofins, BigDecimal ipi,
                                          BigDecimal icmsSt) {
        return new DocumentAmounts(total, icms, pis, cofins, ipi, icmsSt, null, null, null);
    }

    /** O que o cliente paga de fato e o que se deve ao fornecedor: o total menos as retenções. */
    public BigDecimal payable() {
        return total.subtract(issWithheld).subtract(federalWithheld);
    }

    private static BigDecimal money(BigDecimal v) {
        return Objects.requireNonNullElse(v, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_EVEN);
    }
}
