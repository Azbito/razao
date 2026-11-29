package dev.azbito.razao.contabilidade.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

record LancamentoView(
    UUID id,
    UUID empresaId,
    LocalDate data,
    String historico,
    OrigemLancamento origem,
    UUID origemId,
    List<PartidaView> partidas) {

    record PartidaView(String conta, TipoPartida tipo, BigDecimal valor) {
    }
}
