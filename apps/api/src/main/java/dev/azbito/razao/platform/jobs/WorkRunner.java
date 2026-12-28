package dev.azbito.razao.platform.jobs;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.stream.Collectors;

import dev.azbito.razao.platform.tenancy.TenantContext;

import io.micrometer.core.instrument.MeterRegistry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Pega o que venceu na fila e entrega a quem sabe terminar. Reservar é adiar a linha: se o processo
 * morrer no meio, ela vence de novo sozinha. {@code SKIP LOCKED} deixa várias réplicas trabalharem
 * sem pegar o mesmo item.
 */
@Component
public class WorkRunner {

    private static final Logger log = LoggerFactory.getLogger(WorkRunner.class);
    private static final int BATCH = 20;
    private static final Duration LEASE = Duration.ofMinutes(5);
    private static final Duration LONGEST_WAIT = Duration.ofHours(1);
    /** Daqui em diante alguém precisa olhar: vai para a métrica {@code razao.work.stuck}. */
    private static final int STUCK_AFTER = 10;

    private final JdbcClient jdbc;
    private final Map<String, WorkHandler> handlers;
    private final boolean enabled;
    private final AtomicLong stuck;

    WorkRunner(JdbcClient jdbc, List<WorkHandler> handlers, MeterRegistry metrics,
               @Value("${razao.work.enabled:true}") boolean enabled) {
        this.jdbc = jdbc;
        this.handlers = handlers.stream().collect(Collectors.toMap(WorkHandler::kind, Function.identity()));
        this.enabled = enabled;
        this.stuck = metrics.gauge("razao.work.stuck", new AtomicLong());
    }

    @Scheduled(fixedDelayString = "${razao.work.interval:PT5S}", initialDelayString = "PT10S")
    void tick() {
        if (enabled) {
            runDue();
        }
    }

    /** @return quantos trabalhos foram tentados */
    public int runDue() {
        var due = reserve();
        if (due.isEmpty()) {
            return 0;
        }
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            due.forEach(work -> executor.submit(() -> run(work)));
        }
        stuck.set(jdbc.sql("select count(*) from scheduled_work where attempts >= :attempts")
            .param("attempts", STUCK_AFTER).query(Long.class).single());
        return due.size();
    }

    private List<Work> reserve() {
        return jdbc.sql("""
                update scheduled_work set attempts = attempts + 1, run_after = now() + make_interval(secs => :lease)
                 where id in (select id from scheduled_work where run_after <= now()
                               order by run_after limit :batch for update skip locked)
                returning id, tenant_id, kind, record_id, attempts
                """)
            .param("lease", LEASE.toSeconds())
            .param("batch", BATCH)
            .query((rs, _) -> new Work(rs.getObject("id", UUID.class), rs.getObject("tenant_id", UUID.class),
                rs.getString("kind"), rs.getObject("record_id", UUID.class), rs.getInt("attempts")))
            .list();
    }

    private void run(Work work) {
        Optional<Duration> next;
        String error = null;
        try {
            var handler = Optional.ofNullable(handlers.get(work.kind()))
                .orElseThrow(() -> new IllegalStateException("Ninguém trata o trabalho " + work.kind()));
            next = TenantContext.call(work.tenantId(), TenantContext.Actor.SYSTEM,
                () -> handler.run(work.recordId(), work.attempt()));
        } catch (RuntimeException e) {
            log.warn("Trabalho {} do registro {} falhou na tentativa {}", work.kind(), work.recordId(), work.attempt(), e);
            error = String.valueOf(e.getMessage());
            next = Optional.of(backoff(work.attempt()));
        }
        finish(work, next, error);
    }

    private void finish(Work work, Optional<Duration> next, String error) {
        if (next.isEmpty()) {
            jdbc.sql("delete from scheduled_work where id = :id").param("id", work.id()).update();
            return;
        }
        jdbc.sql("""
                update scheduled_work set run_after = now() + make_interval(secs => :delay), last_error = :error where id = :id
                """)
            .param("delay", next.get().toMillis() / 1000.0)
            .param("error", error == null ? null : error.substring(0, Math.min(error.length(), 500)))
            .param("id", work.id())
            .update();
    }

    /** 10 s, 20 s, 40 s... até uma hora. */
    public static Duration backoff(int attempt) {
        Duration wait = Duration.ofSeconds(10L << Math.min(attempt - 1, 10));
        return wait.compareTo(LONGEST_WAIT) > 0 ? LONGEST_WAIT : wait;
    }

    private record Work(UUID id, UUID tenantId, String kind, UUID recordId, int attempt) {
    }
}
