package dev.azbito.razao.fiscal;

import java.math.BigDecimal;

/** Item de uma operação a ser tributada pela calculadora (mercadoria com NCM). */
public record ItemTributavel(
    String descricao,
    String ncm,
    String cst,
    String cClassTrib,
    BigDecimal quantidade,
    String unidade,
    BigDecimal valor) {
}
