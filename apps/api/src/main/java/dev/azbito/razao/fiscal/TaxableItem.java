package dev.azbito.razao.fiscal;

import java.math.BigDecimal;

/**
 * Item de uma operação a ser tributada pela calculadora: mercadoria com NCM ou serviço com NBS, nunca os dois.
 *
 * @param amount   valor do item na nota
 * @param taxBase base da CBS e do IBS: o valor menos ICMS, ISS, PIS e COFINS, que até 2032 ficam fora
 *                dela (LC 214/2025, art. 12, § 2º, V)
 * @param activityCode atividade do Simples Nacional; nula no regime regular
 */
public record TaxableItem(
    String description,
    String commodityCode,
    String serviceCode,
    String taxSituation,
    String taxClassification,
    BigDecimal quantity,
    String unit,
    BigDecimal amount,
    BigDecimal taxBase,
    String activityCode) {
}
