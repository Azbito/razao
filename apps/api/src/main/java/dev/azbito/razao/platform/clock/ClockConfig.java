package dev.azbito.razao.platform.clock;

import java.time.Clock;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Relógio único da aplicação. Regra que depende da data de hoje usa este bean, nunca {@code now()} direto. */
@Configuration(proxyBeanMethods = false)
class ClockConfig {

    private static final Logger log = LoggerFactory.getLogger(ClockConfig.class);

    /**
     * @param offset adianta ou atrasa o relógio em demonstração e teste: serve para ver o sistema
     *               funcionando num mês que ainda não chegou. Em produção fica em zero.
     */
    @Bean
    @ConditionalOnMissingBean
    Clock clock(@Value("${razao.clock-offset:PT0S}") Duration offset) {
        if (offset.isZero()) {
            return Clock.systemUTC();
        }
        log.warn("Relógio deslocado em {}. Use só em demonstração e teste.", offset);
        return Clock.offset(Clock.systemUTC(), offset);
    }
}
