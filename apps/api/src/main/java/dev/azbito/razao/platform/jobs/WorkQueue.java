package dev.azbito.razao.platform.jobs;

import java.time.Duration;
import java.util.UUID;

import dev.azbito.razao.platform.tenancy.TenantContext;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Agenda o que precisa continuar mesmo se a API cair. Entra na transação de quem chama: ou ficam o
 * registro e o trabalho, ou nenhum dos dois. O relógio é o do banco, igual para todas as réplicas.
 */
@Component
public class WorkQueue {

    private final JdbcClient jdbc;

    WorkQueue(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void schedule(String kind, UUID recordId, Duration delay) {
        jdbc.sql("""
                insert into scheduled_work (id, tenant_id, kind, record_id, run_after)
                values (:id, :tenant, :kind, :record, now() + make_interval(secs => :delay))
                on conflict (kind, record_id) do update set run_after = excluded.run_after, attempts = 0
                """)
            .param("id", UUID.randomUUID())
            .param("tenant", TenantContext.require())
            .param("kind", kind)
            .param("record", recordId)
            .param("delay", delay.toMillis() / 1000.0)
            .update();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void done(String kind, UUID recordId) {
        jdbc.sql("delete from scheduled_work where kind = :kind and record_id = :record")
            .param("kind", kind).param("record", recordId).update();
    }
}
