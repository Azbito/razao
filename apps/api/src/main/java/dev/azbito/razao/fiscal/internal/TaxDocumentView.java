package dev.azbito.razao.fiscal.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import dev.azbito.razao.fiscal.Counterparty;
import dev.azbito.razao.fiscal.OperationType;

record TaxDocumentView(
    UUID id,
    UUID companyId,
    OperationType type,
    String model,
    @Nullable String accessKey,
    String number,
    OffsetDateTime issuedAt,
    YearMonth period,
    BigDecimal operationAmount,
    BigDecimal cbs,
    BigDecimal ibsState,
    BigDecimal ibsCity,
    BigDecimal selectiveTax,
    BigDecimal totalAmount,
    boolean simulatedCalculation,
    @Nullable List<ItemView> items,
    @Nullable String series,
    TaxDocument.Source source,
    TaxDocument.Status status,
    @Nullable Counterparty counterparty,
    BigDecimal icms,
    BigDecimal pis,
    BigDecimal cofins,
    BigDecimal ipi,
    BigDecimal icmsSt,
    BigDecimal iss,
    BigDecimal issWithheld,
    BigDecimal federalWithheld,
    BigDecimal payableAmount,
    LocalDate postedOn,
    boolean taxesDue,
    Credit credit,
    @Nullable Instant cancelledAt,
    @Nullable String cancelReason) {

    /** Situação do crédito de CBS e IBS da compra e em que mês ele entrou. */
    record Credit(TaxDocument.CreditStatus status, @Nullable YearMonth period, TaxDocument.@Nullable CreditSource source,
                  BigDecimal cbs, BigDecimal ibs) {
    }

    record ItemView(
        int number,
        String description,
        @Nullable String commodityCode,
        @Nullable String serviceCode,
        @Nullable String serviceListCode,
        @Nullable String taxSituation,
        @Nullable String taxClassification,
        BigDecimal quantity,
        String unit,
        BigDecimal amount,
        BigDecimal taxBase,
        BigDecimal cbsRate,
        BigDecimal cbs,
        BigDecimal ibsStateRate,
        BigDecimal ibsState,
        BigDecimal ibsCityRate,
        BigDecimal ibsCity,
        BigDecimal selectiveTax,
        @Nullable String calculationNote,
        @Nullable String activityCode) {
    }
}
