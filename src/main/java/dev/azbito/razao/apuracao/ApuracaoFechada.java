package dev.azbito.razao.apuracao;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.UUID;

import dev.azbito.razao.plataforma.mensageria.Topicos;

import org.springframework.modulith.events.Externalized;

/**
 * Competência fechada. A contabilidade usa para lançar a compensação entre tributo a
 * recolher e a recuperar. Consumidores externos usam para gerar guia ou alimentar BI.
 */
@Externalized(Topicos.APURACAO_FECHADA + "::#{#this.empresaId().toString()}")
public record ApuracaoFechada(
    UUID apuracaoId,
    UUID escritorioId,
    UUID empresaId,
    YearMonth competencia,
    BigDecimal debitoCbs,
    BigDecimal creditoCbs,
    BigDecimal debitoIbs,
    BigDecimal creditoIbs,
    BigDecimal impostoSeletivo,
    BigDecimal cbsARecolher,
    BigDecimal ibsARecolher,
    BigDecimal saldoCredorCbs,
    BigDecimal saldoCredorIbs) {

    /** Parte do débito de CBS quitada com crédito (do mês e transportado). */
    public BigDecimal cbsCompensada() {
        return debitoCbs.subtract(cbsARecolher);
    }

    public BigDecimal ibsCompensado() {
        return debitoIbs.subtract(ibsARecolher);
    }
}
