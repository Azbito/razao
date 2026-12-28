package dev.azbito.razao.fiscal.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.stream.Collectors;

import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Alíquotas de referência com vigência. Data sem alíquota publicada é recusada, nunca aproximada. */
@Component
class TaxRateTable {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final JdbcClient jdbc;

    TaxRateTable(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record Rates(BigDecimal cbs, BigDecimal ibsState, BigDecimal ibsCity) {
    }

    Rates at(LocalDate day) {
        Map<String, BigDecimal> found = jdbc.sql("select tax, rate from tax_rate where :day between valid_from and valid_to")
            .param("day", day)
            .query((rs, _) -> Map.entry(rs.getString("tax"), rs.getBigDecimal("rate")))
            .list().stream()
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        return new Rates(require(found, "CBS", "CBS", day), require(found, "IBS_STATE", "IBS", day),
            require(found, "IBS_CITY", "IBS", day));
    }

    private static BigDecimal require(Map<String, BigDecimal> found, String tax, String label, LocalDate day) {
        BigDecimal rate = found.get(tax);
        if (rate == null) {
            throw new BusinessRuleException(ErrorCode.FIS_010, label, DAY.format(day)).at("issuedAt");
        }
        return rate;
    }
}
