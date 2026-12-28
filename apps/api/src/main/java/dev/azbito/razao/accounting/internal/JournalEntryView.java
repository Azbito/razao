package dev.azbito.razao.accounting.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

record JournalEntryView(
    UUID id,
    UUID companyId,
    LocalDate postedOn,
    String memo,
    EntryOrigin origin,
    @Nullable UUID originId,
    List<LineView> lines) {

    record LineView(String account, EntrySide side, BigDecimal amount) {
    }
}
