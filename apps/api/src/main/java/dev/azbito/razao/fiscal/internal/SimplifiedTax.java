package dev.azbito.razao.fiscal.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonIgnore;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.companies.Regime;
import dev.azbito.razao.fiscal.CollectionCalendar;
import dev.azbito.razao.fiscal.DocumentTaxes;
import dev.azbito.razao.fiscal.PeriodGuard;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResult;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResult.CalculatedItem;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.tenancy.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Simples Nacional. CBS e IBS da venda saem da alíquota efetiva que o contador informa para o mês e a
 * atividade, a mesma conta da calculadora da Receita para o Simples: valor do item x alíquota.
 */
@Component
class SimplifiedTax {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    /**
     * Venda interna tributada, conforme a tabela da calculadora da Receita para o Simples (1.0.2). No
     * Simples a redução de alíquota não vale: o CST 200 paga a efetiva inteira.
     */
    private static final Set<String> TAXED_SITUATIONS = Set.of("000", "010", "011", "200", "220", "221", "515");
    private static final Set<String> NOT_TAXED = Set.of("010001", "200001", "200016", "200017", "200018", "200026", "200054",
        "220001", "220002", "221002", "221003");
    private static final Set<String> TAXED_ANYWAY = Set.of("400001", "400002", "410014", "410016", "410019", "410020", "410024",
        "410031");

    private final JdbcClient jdbc;
    private final CompanyDirectory companies;
    private final PeriodGuard periods;
    private final CollectionCalendar collection;

    SimplifiedTax(JdbcClient jdbc, CompanyDirectory companies, PeriodGuard periods, CollectionCalendar collection) {
        this.jdbc = jdbc;
        this.companies = companies;
        this.periods = periods;
        this.collection = collection;
    }

    /**
     * @param totalRate alíquota efetiva da guia única, em percentual
     * @param cbsRate   parte da CBS dentro dela; é o crédito que o cliente do regime regular aproveita
     * @param ibsRate   parte do IBS
     */
    record Rate(
        @NotNull @Pattern(regexp = "0[1-9]|1[0-4]") String activityCode,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 4) BigDecimal totalRate,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 4) BigDecimal cbsRate,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 4) BigDecimal ibsRate) {

        @JsonIgnore
        @AssertTrue(message = "{validation.simplified-parts}")
        public boolean isPartsWithinTotal() {
            return totalRate == null || cbsRate == null || ibsRate == null || cbsRate.add(ibsRate).compareTo(totalRate) <= 0;
        }
    }

    record MonthRates(@NotEmpty List<@Valid Rate> rates) {
    }

    record Month(YearMonth period, List<Rate> rates) {
    }

    CalculationResult calculate(CompanyInfo company, NewTaxDocument document) {
        YearMonth period = YearMonth.from(document.taxDate());
        boolean collected = collection.collected(period);
        Map<String, Rate> rates = collected ? rates(company.taxIdRoot(), period) : Map.of();
        var items = new ArrayList<CalculatedItem>();
        for (int i = 0; i < document.items().size(); i++) {
            var item = document.items().get(i);
            boolean taxed = collected && taxed(item);
            Rate rate = taxed ? rates.get(item.simplifiedActivity()) : null;
            if (taxed && rate == null) {
                throw new BusinessRuleException(ErrorCode.FIS_019, item.simplifiedActivity(), period.toString())
                    .at("items[" + i + "].activityCode");
            }
            items.add(taxed
                ? new CalculatedItem(i + 1, item.taxSituation(), item.taxClassification(), item.amount(), rate.cbsRate(), percent(item.amount(), rate.cbsRate()),
                    rate.ibsRate(), percent(item.amount(), rate.ibsRate()), BigDecimal.ZERO, ZERO, ZERO,
                    "Simples Nacional: valor do item pela alíquota efetiva de " + period, null, null, null)
                : new CalculatedItem(i + 1, item.taxSituation(), item.taxClassification(), ZERO, BigDecimal.ZERO, ZERO, BigDecimal.ZERO, ZERO,
                    BigDecimal.ZERO, ZERO, ZERO, "Simples Nacional: sem CBS e IBS neste item", null, null, null));
        }
        return new CalculationResult(List.copyOf(items), new DocumentTaxes(document.operationAmount(),
            sum(items, CalculatedItem::cbs), sum(items, CalculatedItem::ibsState), ZERO, ZERO), false);
    }

    /** Imunidade, exportação, tributação monofásica: a venda conta na receita e não paga CBS nem IBS. */
    private static boolean taxed(NewTaxDocument.Item item) {
        return !"90".equals(item.simplifiedActivity())
            && (TAXED_SITUATIONS.contains(item.taxSituation()) && !NOT_TAXED.contains(item.taxClassification()) || TAXED_ANYWAY.contains(item.taxClassification()));
    }

    @Transactional(readOnly = true)
    List<Month> list(UUID companyId, int year) {
        String root = companies.require(companyId).taxIdRoot();
        return jdbc.sql("""
                select period, activity_code, total_rate, cbs_rate, ibs_rate from simplified_tax_rate
                 where tax_id_root = :root and period between :from and :to order by period, activity_code
                """)
            .param("root", root)
            .param("from", LocalDate.of(year, 1, 1))
            .param("to", LocalDate.of(year, 12, 1))
            .query((rs, _) -> Map.entry(YearMonth.from(rs.getObject("period", LocalDate.class)),
                new Rate(rs.getString("activity_code"), rs.getBigDecimal("total_rate"), rs.getBigDecimal("cbs_rate"),
                    rs.getBigDecimal("ibs_rate"))))
            .list().stream()
            .collect(Collectors.groupingBy(Map.Entry::getKey, java.util.TreeMap::new,
                Collectors.mapping(Map.Entry::getValue, Collectors.toList())))
            .entrySet().stream().map(e -> new Month(e.getKey(), e.getValue())).toList();
    }

    /** Troca as alíquotas do mês inteiro. Mês fechado não muda; nota já registrada fica com a que usou. */
    @Transactional
    Month save(UUID companyId, YearMonth period, MonthRates month) {
        var company = companies.require(companyId);
        if (company.regime() != Regime.SIMPLIFIED) {
            throw new BusinessRuleException(ErrorCode.FIS_020);
        }
        periods.requireOpen(companyId, period);
        String root = company.taxIdRoot();
        jdbc.sql("delete from simplified_tax_rate where tax_id_root = :root and period = :period")
            .param("root", root).param("period", period.atDay(1)).update();
        // Uma ida ao banco para todas as atividades. A repetida é recusada pela chave primária.
        var rates = month.rates().stream().collect(Collectors.toMap(Rate::activityCode, Function.identity(), (_, last) -> last,
            java.util.TreeMap::new)).values();
        jdbc.sql("""
                insert into simplified_tax_rate (tenant_id, tax_id_root, period, activity_code, total_rate, cbs_rate, ibs_rate)
                select :tenant, :root, :period, r.* from unnest(cast(:codes as text[]), cast(:totals as numeric[]),
                    cast(:cbs as numeric[]), cast(:ibs as numeric[])) as r
                """)
            .param("tenant", TenantContext.require())
            .param("root", root)
            .param("period", period.atDay(1))
            .param("codes", array(rates, Rate::activityCode))
            .param("totals", array(rates, r -> r.totalRate().toPlainString()))
            .param("cbs", array(rates, r -> r.cbsRate().toPlainString()))
            .param("ibs", array(rates, r -> r.ibsRate().toPlainString()))
            .update();
        return new Month(period, List.copyOf(rates));
    }

    /** Só códigos e números, já validados: não há o que escapar. */
    private static String array(java.util.Collection<Rate> rates, Function<Rate, String> field) {
        return rates.stream().map(field).collect(Collectors.joining(",", "{", "}"));
    }

    Optional<BigDecimal> totalRate(CompanyInfo company, YearMonth period, String activityCode) {
        return company.regime() == Regime.SIMPLIFIED
            ? Optional.ofNullable(rates(company.taxIdRoot(), period).get(activityCode)).map(Rate::totalRate) : Optional.empty();
    }

    private Map<String, Rate> rates(String root, YearMonth period) {
        return jdbc.sql("""
                select activity_code, total_rate, cbs_rate, ibs_rate from simplified_tax_rate
                 where tax_id_root = :root and period = :period
                """)
            .param("root", root)
            .param("period", period.atDay(1))
            .query((rs, _) -> new Rate(rs.getString("activity_code"), rs.getBigDecimal("total_rate"), rs.getBigDecimal("cbs_rate"),
                rs.getBigDecimal("ibs_rate")))
            .list().stream()
            .collect(Collectors.toMap(Rate::activityCode, Function.identity()));
    }

    private static BigDecimal percent(BigDecimal base, BigDecimal rate) {
        return base.multiply(rate).divide(HUNDRED, 2, RoundingMode.HALF_EVEN);
    }

    private static BigDecimal sum(List<CalculatedItem> items, Function<CalculatedItem, BigDecimal> field) {
        return items.stream().map(field).reduce(ZERO, BigDecimal::add);
    }
}
