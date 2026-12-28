package dev.azbito.razao.taxperiod.internal;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.fiscal.PeriodGuard;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Trava por raiz de CNPJ. Quem registra pega a compartilhada e quem fecha pega a exclusiva: o
 * fechamento espera os registros em andamento, e nenhum documento fica de fora da soma.
 */
@Component
class TaxPeriodLock implements PeriodGuard {

    private final JdbcClient jdbc;
    private final CompanyDirectory companies;

    TaxPeriodLock(JdbcClient jdbc, CompanyDirectory companies) {
        this.jdbc = jdbc;
        this.companies = companies;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireOpen(UUID companyId, YearMonth period) {
        if (lastClosed(companyId).filter(last -> !period.isAfter(last)).isPresent()) {
            throw new BusinessRuleException(ErrorCode.APU_004, period.toString());
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public YearMonth firstOpenFrom(UUID companyId, YearMonth period) {
        return lastClosed(companyId).filter(last -> !period.isAfter(last)).map(last -> last.plusMonths(1)).orElse(period);
    }

    /** Mês anterior ao primeiro fechamento também conta como fechado: por isso a comparação é com o último. */
    private Optional<YearMonth> lastClosed(UUID companyId) {
        String root = companies.require(companyId).taxIdRoot();
        lock("pg_advisory_xact_lock_shared", root);
        return jdbc.sql("select max(period) as last from tax_period_closing where tax_id_root = :root and status = 'CLOSED'")
            .param("root", root)
            .query((rs, _) -> Optional.ofNullable(rs.getObject("last", LocalDate.class)).map(YearMonth::from))
            .single();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void exclusive(String root) {
        lock("pg_advisory_xact_lock", root);
    }

    private void lock(String function, String root) {
        jdbc.sql("select " + function + "(hashtextextended(app_tenant()::text || :root, 0))")
            .param("root", root)
            .query((_, _) -> true)
            .single();
    }
}
