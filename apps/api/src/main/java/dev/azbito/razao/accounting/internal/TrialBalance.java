package dev.azbito.razao.accounting.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyDirectory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Balancete de verificação. Query de leitura em SQL puro (CQRS leve): agregação no banco,
 * sem carregar entidades. Uma única passada com agregação condicional separa o movimento
 * anterior ao período do movimento do período. O saldo respeita a natureza da conta
 * (devedora: débitos - créditos; credora: créditos - débitos).
 */
@Component
class TrialBalance {

    private final JdbcClient jdbc;
    private final CompanyDirectory companies;

    TrialBalance(JdbcClient jdbc, CompanyDirectory companies) {
        this.jdbc = jdbc;
        this.companies = companies;
    }

    record Line(String account, String name, Account.NormalSide normalSide,
                 BigDecimal openingBalance, BigDecimal debits, BigDecimal credits, BigDecimal closingBalance) {
    }

    record Result(UUID companyId, LocalDate start, LocalDate end, List<Line> accounts,
                     BigDecimal totalDebits, BigDecimal totalCredits, boolean balanced) {
    }

    @Transactional(readOnly = true)
    Result generate(UUID companyId, LocalDate start, LocalDate end) {
        companies.require(companyId);
        List<Line> lines = jdbc.sql("""
                with movement as (
                    select p.account_code,
                           sum(case when l.posted_on <  :start and p.side = 'D' then p.amount else 0 end) as debits_before,
                           sum(case when l.posted_on <  :start and p.side = 'C' then p.amount else 0 end) as credits_before,
                           sum(case when l.posted_on >= :start and p.side = 'D' then p.amount else 0 end) as debits,
                           sum(case when l.posted_on >= :start and p.side = 'C' then p.amount else 0 end) as credits
                      from journal_entry l
                      join journal_entry_line p on p.entry_id = l.id
                     where l.company_id = :company
                       and l.posted_on <= :end
                     group by p.account_code
                )
                select c.code, c.name, c.normal_side,
                       case when c.normal_side = 'DEBIT' then m.debits_before - m.credits_before else m.credits_before - m.debits_before end as opening_balance,
                       m.debits, m.credits,
                       case when c.normal_side = 'DEBIT' then (m.debits_before + m.debits) - (m.credits_before + m.credits)
                            else (m.credits_before + m.credits) - (m.debits_before + m.debits) end as closing_balance
                  from movement m
                  join account c on c.code = m.account_code
                 order by c.code
                """)
            .param("company", companyId)
            .param("start", start)
            .param("end", end)
            .query((rs, i) -> new Line(
                rs.getString("code"), rs.getString("name"), Account.NormalSide.valueOf(rs.getString("normal_side")),
                rs.getBigDecimal("opening_balance"), rs.getBigDecimal("debits"), rs.getBigDecimal("credits"),
                rs.getBigDecimal("closing_balance")))
            .list();

        BigDecimal debits = lines.stream().map(Line::debits).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = lines.stream().map(Line::credits).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Result(companyId, start, end, lines, debits, credits, debits.compareTo(credits) == 0);
    }
}
