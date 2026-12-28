package dev.azbito.razao.taxperiod.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

/**
 * @param collected         falso no período de teste: os valores são só informativos
 * @param dueOn             vencimento: último dia útil do mês seguinte (Decreto 12.955/2026, art. 45)
 * @param pendingCreditCbs  crédito de compras que ainda espera confirmação; não entrou na conta
 * @param canClose          o mês pode ser fechado agora
 * @param canReopen         é o último mês fechado
 * @param previousOpen      mês que precisa ser fechado antes deste, se houver
 * @param simplifiedTax     guia única do Simples Nacional sobre as vendas do mês; ausente no regime regular
 * @param missingRates      atividades do Simples com venda e sem alíquota efetiva informada
 * @param companies         a parte de cada estabelecimento, quando há mais de um
 * @param history           fechamentos deste mês, inclusive os reabertos
 */
record TaxPeriodView(
    UUID companyId,
    YearMonth period,
    Status status,
    int documentCount,
    BigDecimal debitCbs,
    BigDecimal creditCbs,
    BigDecimal carriedCbs,
    BigDecimal cbsPayable,
    BigDecimal cbsCreditBalance,
    BigDecimal debitIbs,
    BigDecimal creditIbs,
    BigDecimal carriedIbs,
    BigDecimal ibsPayable,
    BigDecimal ibsCreditBalance,
    BigDecimal selectiveTax,
    @Nullable Instant closedAt,
    boolean collected,
    @Nullable LocalDate dueOn,
    int pendingCreditDocuments,
    BigDecimal pendingCreditCbs,
    BigDecimal pendingCreditIbs,
    boolean canClose,
    boolean canReopen,
    @Nullable YearMonth previousOpen,
    @Nullable BigDecimal simplifiedTax,
    @Nullable List<String> missingRates,
    @Nullable List<Company> companies,
    List<Closing> history) {

    enum Status { OPEN, CLOSED }

    record Company(UUID id, String taxId, String legalName, int documents, BigDecimal debitCbs, BigDecimal creditCbs,
                   BigDecimal debitIbs, BigDecimal creditIbs) {
    }

    record Closing(UUID id, TaxPeriodClosing.Status status, Instant closedAt, String closedBy, @Nullable Instant reopenedAt,
                   @Nullable String reopenedBy, @Nullable String reopenReason) {
    }
}
