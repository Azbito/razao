package dev.azbito.razao.fiscal.internal;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;

import dev.azbito.razao.fiscal.CollectionCalendar;
import dev.azbito.razao.fiscal.TaxTotals;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Soma no banco. Em mês cobrado entram os débitos das vendas do mês e os créditos confirmados nele,
 * de qualquer compra; em mês de teste, tudo o que os documentos do mês destacam.
 */
@Component
class TaxTotalsQuery implements TaxTotals {

    private static final String MOVEMENTS = """
        with movement as (
            select company_id, period as period, 1 as documents,
                   -- Venda pelo Simples em mês cobrado: o tributo vai na guia única, não aqui.
                   case when type = 'SALE' and (taxes_due or period < :start) then cbs else 0 end as debit_cbs,
                   case when type = 'SALE' and (taxes_due or period < :start) then ibs_state + ibs_city else 0 end as debit_ibs,
                   case when type = 'SALE' then selective_tax else 0 end as selective_tax,
                   case when type = 'SALE' then operation_amount else 0 end as revenue,
                   case when type = 'PURCHASE' and not taxes_due then cbs else 0 end as credit_cbs,
                   case when type = 'PURCHASE' and not taxes_due then ibs_state + ibs_city else 0 end as credit_ibs
              from tax_document
             where company_id in (:companies) and status = 'ACTIVE'
            union all
            select company_id, credit_period, 0, 0, 0, 0, 0, credited_cbs, credited_ibs
              from tax_document
             where company_id in (:companies) and status = 'ACTIVE' and credit_status = 'CONFIRMED'
        )
        """;

    private static final String SUMS = """
        sum(documents) as documents, sum(debit_cbs) as debit_cbs, sum(debit_ibs) as debit_ibs,
        sum(selective_tax) as selective_tax, sum(revenue) as revenue,
        -- Compra do período de teste lançada num mês cobrado não gera crédito.
        sum(credit_cbs) filter (where period < :start or documents = 0) as credit_cbs,
        sum(credit_ibs) filter (where period < :start or documents = 0) as credit_ibs
        """;

    private final JdbcClient jdbc;
    private final CollectionCalendar calendar;

    TaxTotalsQuery(JdbcClient jdbc, CollectionCalendar calendar) {
        this.jdbc = jdbc;
        this.calendar = calendar;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Totals> byPeriod(List<UUID> companyIds, YearMonth from, YearMonth to) {
        return jdbc.sql(MOVEMENTS + "select null::uuid as company_id, period, " + SUMS
                + " from movement where period between :from and :to group by period order by period")
            .param("companies", companyIds)
            .param("start", calendar.start().atDay(1))
            .param("from", from.atDay(1))
            .param("to", to.atDay(1))
            .query(TaxTotalsQuery::totals)
            .list();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Totals> byCompany(List<UUID> companyIds, YearMonth period) {
        return jdbc.sql(MOVEMENTS + "select company_id as company_id, period, " + SUMS
                + " from movement where period = :period group by company_id, period")
            .param("companies", companyIds)
            .param("start", calendar.start().atDay(1))
            .param("period", period.atDay(1))
            .query(TaxTotalsQuery::totals)
            .list();
    }

    @Override
    @Transactional(readOnly = true)
    public Pending pendingCredits(List<UUID> companyIds, YearMonth until) {
        return jdbc.sql("""
                select count(*) as documents, coalesce(sum(cbs), 0) as cbs, coalesce(sum(ibs_state + ibs_city), 0) as ibs
                  from tax_document
                 where company_id in (:companies) and status = 'ACTIVE' and credit_status = 'PENDING'
                   and period <= :until
                """)
            .param("companies", companyIds)
            .param("until", until.atDay(1))
            .query((rs, _) -> new Pending(rs.getInt("documents"), rs.getBigDecimal("cbs"), rs.getBigDecimal("ibs")))
            .single();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<YearMonth> firstPeriod(List<UUID> companyIds) {
        return jdbc.sql("select min(period) as first from tax_document where company_id in (:companies) and status = 'ACTIVE'")
            .param("companies", companyIds)
            .query((rs, _) -> Optional.ofNullable(rs.getObject("first", LocalDate.class)).map(YearMonth::from))
            .single();
    }

    @Override
    @Transactional(readOnly = true)
    public Simplified simplified(List<UUID> companyIds, YearMonth period) {
        var byCompany = new HashMap<UUID, BigDecimal>();
        var missing = new TreeSet<String>();
        jdbc.sql("""
                select d.company_id, i.activity_code, max(r.total_rate) as rate,
                       round(sum(i.amount) * max(r.total_rate) / 100, 2) as tax
                  from tax_document d
                  join tax_document_item i on i.document_id = d.id
                  join company e on e.id = d.company_id
                  left join simplified_tax_rate r on r.tax_id_root = e.tax_id_root and r.period = d.period
                                                 and r.activity_code = i.activity_code
                 where d.company_id in (:companies) and d.period = :period and d.status = 'ACTIVE' and d.type = 'SALE'
                   and i.activity_code is not null and i.activity_code <> '90'
                 group by d.company_id, i.activity_code
                """)
            .param("companies", companyIds)
            .param("period", period.atDay(1))
            .query(rs -> {
                if (rs.getBigDecimal("rate") == null) {
                    missing.add(rs.getString("activity_code"));
                } else {
                    byCompany.merge(rs.getObject("company_id", UUID.class), rs.getBigDecimal("tax"), BigDecimal::add);
                }
            });
        return new Simplified(Map.copyOf(byCompany), List.copyOf(missing));
    }

    private static Totals totals(ResultSet rs, int row) throws SQLException {
        return new Totals(rs.getObject("company_id", UUID.class), YearMonth.from(rs.getObject("period", LocalDate.class)),
            rs.getInt("documents"), money(rs, "debit_cbs"), money(rs, "credit_cbs"), money(rs, "debit_ibs"),
            money(rs, "credit_ibs"), money(rs, "selective_tax"), money(rs, "revenue"));
    }

    private static BigDecimal money(ResultSet rs, String column) throws SQLException {
        BigDecimal value = rs.getBigDecimal(column);
        return (value == null ? BigDecimal.ZERO : value).setScale(2);
    }
}
