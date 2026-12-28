package dev.azbito.razao.platform.messaging;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.IncompleteEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Reenvia publicações de eventos que ficaram pendentes no outbox (listener lançou exceção,
 * banco caiu no meio, pod morreu). Como todo listener é idempotente, reenviar a mesma
 * publicação de mais de uma réplica não duplica lançamento.
 * <p>
 * Depois de {@value #FAST_ATTEMPTS} tentativas o evento passa a ser tentado de hora em hora, para um
 * defeito num só evento não ocupar o sistema. Ele nunca é descartado: a métrica
 * {@code razao.outbox.stuck} e o erro no log avisam que alguém precisa olhar.
 */
@Component
@ConditionalOnProperty(name = "razao.events.resubmission.enabled", havingValue = "true", matchIfMissing = true)
class EventResubmission {

    private static final Logger log = LoggerFactory.getLogger(EventResubmission.class);
    static final int FAST_ATTEMPTS = 10;

    private final IncompleteEventPublications pending;
    private final JdbcClient jdbc;
    private final Duration minimumAge;
    private final AtomicLong stuck;

    EventResubmission(IncompleteEventPublications pending, JdbcClient jdbc, MeterRegistry metrics,
                     @Value("${razao.events.resubmission.minimum-age:PT2M}") Duration minimumAge) {
        this.pending = pending;
        this.jdbc = jdbc;
        this.minimumAge = minimumAge;
        this.stuck = metrics.gauge("razao.outbox.stuck", new AtomicLong());
    }

    @Scheduled(fixedDelayString = "${razao.events.resubmission.interval:PT1M}", initialDelayString = "PT1M")
    void resubmit() {
        pending.resubmitIncompletePublications(ResubmissionOptions.defaults().withMinAge(minimumAge)
            .withFilter(p -> p.getCompletionAttempts() < FAST_ATTEMPTS));
        stuck.set(countStuck());
    }

    @Scheduled(fixedDelay = 3_600_000, initialDelay = 600_000)
    void retryStuck() {
        long count = countStuck();
        if (count > 0) {
            log.error("{} eventos falharam {} vezes ou mais: há documento sem lançamento na contabilidade. "
                + "Veja a causa no log do listener; a próxima tentativa é agora.", count, FAST_ATTEMPTS);
            pending.resubmitIncompletePublications(ResubmissionOptions.defaults().withMinAge(minimumAge)
                .withFilter(p -> p.getCompletionAttempts() >= FAST_ATTEMPTS));
        }
    }

    private long countStuck() {
        return jdbc.sql("select count(*) from event_publication where completion_date is null and completion_attempts >= :attempts")
            .param("attempts", FAST_ATTEMPTS)
            .query(Long.class).single();
    }
}
