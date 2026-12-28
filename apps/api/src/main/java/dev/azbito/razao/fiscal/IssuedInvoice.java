package dev.azbito.razao.fiscal;

import java.time.OffsetDateTime;
import java.util.List;

/** NF-e emitida pelo próprio sistema e já autorizada, com os tributos usados no XML. */
public record IssuedInvoice(
    String accessKey,
    String series,
    String number,
    OffsetDateTime issuedAt,
    Counterparty counterparty,
    List<TaxableItem> items,
    CalculatedTaxes taxes,
    DocumentAmounts amounts) {
}
