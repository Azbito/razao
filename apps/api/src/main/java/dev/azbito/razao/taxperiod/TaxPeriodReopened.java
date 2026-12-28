package dev.azbito.razao.taxperiod;

import dev.azbito.razao.platform.messaging.Topics;
import org.springframework.modulith.events.Externalized;

/** Mês reaberto. Leva o fechamento desfeito inteiro, para a contabilidade saber o que estornar. */
@Externalized(Topics.TAX_PERIOD_REOPENED + "::#{#this.closing().companyId().toString()}")
public record TaxPeriodReopened(TaxPeriodClosed closing, String reason) {
}
