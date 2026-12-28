/**
 * Apuração mensal de CBS e IBS (não cumulatividade): débitos das saídas menos créditos das
 * entradas, somando matriz e filiais, com transporte de saldo credor entre competências. Publica
 * {@link dev.azbito.razao.taxperiod.TaxPeriodClosed} e {@link dev.azbito.razao.taxperiod.TaxPeriodReopened}.
 */
@ApplicationModule(displayName = "Apuração")
package dev.azbito.razao.taxperiod;

import org.springframework.modulith.ApplicationModule;
