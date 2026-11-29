package dev.azbito.razao.fiscal;

import java.time.OffsetDateTime;
import java.util.List;

/** NF-e emitida pelo próprio sistema e já autorizada, com os tributos usados no XML. */
public record NotaEmitida(
    String chaveAcesso,
    String numero,
    OffsetDateTime emitidaEm,
    List<ItemTributavel> itens,
    TributosCalculados tributos) {
}
