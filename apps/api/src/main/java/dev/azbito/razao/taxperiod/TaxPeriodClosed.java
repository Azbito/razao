package dev.azbito.razao.taxperiod;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.platform.messaging.Topics;
import org.springframework.modulith.events.Externalized;

/**
 * Competência fechada, somando todos os estabelecimentos da raiz do CNPJ. A contabilidade usa para
 * lançar a compensação entre tributo a recolher e a recuperar. Consumidores externos usam para gerar
 * guia ou alimentar BI.
 *
 * @param companyId   a matriz ou, sem ela no cadastro, o estabelecimento de menor número de ordem
 * @param collected   falso no período de teste: valores informativos, sem nada a recolher
 * @param companies   a parte de cada estabelecimento; a da matriz está sempre na lista
 */
@Externalized(Topics.TAX_PERIOD_CLOSED + "::#{#this.companyId().toString()}")
public record TaxPeriodClosed(
    UUID closingId,
    UUID tenantId,
    UUID companyId,
    YearMonth period,
    BigDecimal debitCbs,
    BigDecimal creditCbs,
    BigDecimal debitIbs,
    BigDecimal creditIbs,
    BigDecimal selectiveTax,
    BigDecimal cbsPayable,
    BigDecimal ibsPayable,
    BigDecimal cbsCreditBalance,
    BigDecimal ibsCreditBalance,
    boolean collected,
    List<CompanyShare> companies) {

    /**
     * @param id            identifica o lançamento do fechamento na contabilidade deste estabelecimento
     * @param simplifiedTax guia única do Simples Nacional sobre as vendas do estabelecimento; zero no regime regular
     */
    public record CompanyShare(UUID id, UUID companyId, BigDecimal debitCbs, BigDecimal creditCbs, BigDecimal debitIbs,
                               BigDecimal creditIbs, BigDecimal selectiveTax, BigDecimal simplifiedTax) {
    }

    /** Parte do débito de CBS quitada com crédito (do mês e transportado). */
    public BigDecimal cbsOffset() {
        return debitCbs.subtract(cbsPayable);
    }

    public BigDecimal ibsOffset() {
        return debitIbs.subtract(ibsPayable);
    }
}
