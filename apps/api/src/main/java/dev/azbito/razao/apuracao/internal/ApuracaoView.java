package dev.azbito.razao.apuracao.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.UUID;

record ApuracaoView(
    UUID id,
    UUID empresaId,
    YearMonth competencia,
    String status,
    int quantidadeDocumentos,
    BigDecimal debitoCbs,
    BigDecimal creditoCbs,
    BigDecimal creditoAnteriorCbs,
    BigDecimal cbsARecolher,
    BigDecimal saldoCredorCbs,
    BigDecimal debitoIbs,
    BigDecimal creditoIbs,
    BigDecimal creditoAnteriorIbs,
    BigDecimal ibsARecolher,
    BigDecimal saldoCredorIbs,
    BigDecimal impostoSeletivo,
    Instant fechadaEm) {
}
