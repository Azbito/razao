package dev.azbito.razao.fiscal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Totais de um documento fiscal, em reais com 2 casas.
 *
 * @param valorOperacao soma do valor dos itens (sem os tributos "por fora")
 * @param cbs           Contribuição sobre Bens e Serviços (federal)
 * @param ibsUf         parcela estadual do IBS
 * @param ibsMunicipio  parcela municipal do IBS
 * @param impostoSeletivo Imposto Seletivo (não gera crédito)
 */
public record TotaisTributos(
    BigDecimal valorOperacao,
    BigDecimal cbs,
    BigDecimal ibsUf,
    BigDecimal ibsMunicipio,
    BigDecimal impostoSeletivo) {

    public static final TotaisTributos ZERO = new TotaisTributos(
        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

    public TotaisTributos {
        valorOperacao = reais(valorOperacao);
        cbs = reais(cbs);
        ibsUf = reais(ibsUf);
        ibsMunicipio = reais(ibsMunicipio);
        impostoSeletivo = reais(impostoSeletivo);
    }

    public BigDecimal ibs() {
        return ibsUf.add(ibsMunicipio);
    }

    /** Valor total do documento: operação + IS + CBS + IBS. */
    public BigDecimal valorTotal() {
        return valorOperacao.add(impostoSeletivo).add(cbs).add(ibs());
    }

    private static BigDecimal reais(BigDecimal v) {
        return Objects.requireNonNullElse(v, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_EVEN);
    }
}
