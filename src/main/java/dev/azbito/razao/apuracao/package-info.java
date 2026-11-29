/**
 * Apuração mensal de CBS e IBS (não cumulatividade): débitos das saídas menos créditos das
 * entradas, com transporte de saldo credor entre competências. Publica
 * {@link dev.azbito.razao.apuracao.ApuracaoFechada}.
 */
@ApplicationModule(displayName = "Apuração")
package dev.azbito.razao.apuracao;

import org.springframework.modulith.ApplicationModule;
