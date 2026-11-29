package dev.azbito.razao.fiscal;

import java.math.BigDecimal;
import java.util.List;
import java.util.NoSuchElementException;

/** CBS, IBS e IS calculados pela calculadora da Receita, item a item, com os totais. */
public record TributosCalculados(List<Item> itens, TotaisTributos totais, boolean simulado) {

    public Item item(int numero) {
        return itens.stream().filter(i -> i.numero() == numero).findFirst()
            .orElseThrow(() -> new NoSuchElementException("Item " + numero + " sem cálculo"));
    }

    public record Item(
        int numero,
        String cst,
        String cClassTrib,
        BigDecimal baseCalculo,
        Parcela cbs,
        Parcela ibsUf,
        Parcela ibsMunicipio,
        BigDecimal impostoSeletivo,
        String memoriaCalculo) {
    }

    /**
     * @param percentualReducao nulo quando não há redução; aí a nominal é igual à efetiva
     */
    public record Parcela(BigDecimal aliquotaNominal, BigDecimal percentualReducao, BigDecimal aliquotaEfetiva,
                          BigDecimal valor) {
    }
}
