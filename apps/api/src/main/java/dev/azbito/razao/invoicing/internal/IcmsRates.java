package dev.azbito.razao.invoicing.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Alíquotas de ICMS que valem quando nem o perfil nem o pedido informam. */
@Component
class IcmsRates {

    private static final BigDecimal IMPORTED = new BigDecimal("4");
    private static final BigDecimal REDUCED = new BigDecimal("7");
    private static final BigDecimal GENERAL = new BigDecimal("12");
    /** Mercadoria importada ou com mais de 40% de conteúdo importado (Resolução do Senado 13/2012). */
    private static final Set<Integer> IMPORTED_ORIGINS = Set.of(1, 2, 3, 8);
    private static final Set<String> SOUTH_AND_SOUTHEAST = Set.of("SP", "RJ", "MG", "PR", "SC", "RS");

    private final JdbcClient jdbc;

    IcmsRates(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record Rate(BigDecimal rate, BigDecimal fund) {
    }

    /** Alíquota geral do estado na data. É sugestão: há produtos com alíquota própria. */
    @Transactional(readOnly = true)
    public Rate of(String state, LocalDate on) {
        return jdbc.sql("""
                select rate, fund_rate from state_icms_rate where state = :state
                 order by (valid_from <= :on) desc, abs(valid_from - :on) limit 1
                """)
            .param("state", state)
            .param("on", on)
            .query((rs, _) -> new Rate(rs.getBigDecimal("rate"), rs.getBigDecimal("fund_rate")))
            .single();
    }

    /**
     * Resolução do Senado 22/1989: 7% do Sul e do Sudeste (menos o Espírito Santo) para o Norte, o
     * Nordeste, o Centro-Oeste e o Espírito Santo; 12% no resto. Importado: 4%.
     */
    static BigDecimal interstate(String origin, String destination, int merchandiseOrigin) {
        if (IMPORTED_ORIGINS.contains(merchandiseOrigin)) {
            return IMPORTED;
        }
        return SOUTH_AND_SOUTHEAST.contains(origin) && !SOUTH_AND_SOUTHEAST.contains(destination) ? REDUCED : GENERAL;
    }
}
