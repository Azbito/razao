package dev.azbito.razao.fiscal.internal.calculadora;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import dev.azbito.razao.fiscal.TotaisTributos;

/** Resultado da calculadora já convertido para o modelo do sistema. */
public record ResultadoCalculo(List<ItemCalculado> itens, TotaisTributos totais, boolean simulado) {

    public Optional<ItemCalculado> item(int numero) {
        return itens.stream().filter(i -> i.numero() == numero).findFirst();
    }

    /** Alíquotas em percentual, já com redução aplicada (alíquota efetiva). */
    public record ItemCalculado(
        int numero,
        String cst,
        String cClassTrib,
        BigDecimal baseCalculo,
        BigDecimal aliquotaCbs,
        BigDecimal cbs,
        BigDecimal aliquotaIbsUf,
        BigDecimal ibsUf,
        BigDecimal aliquotaIbsMunicipio,
        BigDecimal ibsMunicipio,
        BigDecimal impostoSeletivo,
        String memoriaCalculo,
        Reducao reducaoCbs,
        Reducao reducaoIbsUf,
        Reducao reducaoIbsMunicipio) {
    }

    /**
     * Grupo gRed: a NF-e informa a alíquota nominal, o percentual de redução e a efetiva.
     * Nulo quando não há redução.
     */
    public record Reducao(BigDecimal aliquotaNominal, BigDecimal percentual) {
    }
}
