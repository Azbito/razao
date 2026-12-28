package dev.azbito.razao.fiscal;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Somas dos documentos ativos, feitas no banco. É a única fonte da apuração. */
public interface TaxTotals {

    /** Meses com algum movimento, em ordem, somando todos os estabelecimentos. */
    List<Totals> byPeriod(List<UUID> companyIds, YearMonth from, YearMonth to);

    /** O mesmo mês separado por estabelecimento. */
    List<Totals> byCompany(List<UUID> companyIds, YearMonth period);

    /** Créditos de compras até o fim do mês que ainda esperam confirmação. */
    Pending pendingCredits(List<UUID> companyIds, YearMonth until);

    Optional<YearMonth> firstPeriod(List<UUID> companyIds);

    /**
     * Guia única do Simples Nacional: a receita de cada atividade no mês pela alíquota efetiva dela.
     *
     * @return valor por estabelecimento e as atividades com venda e sem alíquota informada
     */
    Simplified simplified(List<UUID> companyIds, YearMonth period);

    /**
     * @param companyId nulo quando soma todos os estabelecimentos
     * @param creditCbs em mês cobrado, só o crédito confirmado nele; em mês de teste, o destacado nas compras
     * @param revenue   soma do valor das vendas
     */
    record Totals(UUID companyId, YearMonth period, int documents, BigDecimal debitCbs, BigDecimal creditCbs,
                  BigDecimal debitIbs, BigDecimal creditIbs, BigDecimal selectiveTax, BigDecimal revenue) {

        public static Totals empty(UUID companyId, YearMonth period) {
            var zero = BigDecimal.ZERO.setScale(2);
            return new Totals(companyId, period, 0, zero, zero, zero, zero, zero, zero);
        }
    }

    record Pending(int documents, BigDecimal cbs, BigDecimal ibs) {
    }

    record Simplified(Map<UUID, BigDecimal> byCompany, List<String> missingActivities) {

        public BigDecimal total() {
            return byCompany.values().stream().reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        }
    }
}
