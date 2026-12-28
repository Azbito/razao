package dev.azbito.razao.platform.idempotency;

import java.util.Optional;

import dev.azbito.razao.platform.tenancy.TenantContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Cada operação é uma transação própria: a chave precisa ficar visível antes de o pedido terminar. */
@Component
public class IdempotencyStore {

    /** Depois disso um pedido sem resposta é de um processo que morreu, e a chave pode ser reaproveitada. */
    private static final String ABANDONED_AFTER = "5 minutes";
    private static final String KEPT_FOR = "2 days";

    private final JdbcClient jdbc;

    IdempotencyStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record Saved(String requestHash, Integer status, String location, String body) {
    }

    boolean start(String key, String requestHash) {
        jdbc.sql("""
                delete from idempotency_key
                 where tenant_id = :tenant
                   and (created_at < now() - cast(:kept as interval)
                        or (key = :key and status is null and created_at < now() - cast(:abandoned as interval)))
                """)
            .param("tenant", TenantContext.require()).param("key", key)
            .param("kept", KEPT_FOR).param("abandoned", ABANDONED_AFTER)
            .update();
        return jdbc.sql("""
                insert into idempotency_key (tenant_id, key, request_hash) values (:tenant, :key, :hash)
                on conflict do nothing
                """)
            .param("tenant", TenantContext.require()).param("key", key).param("hash", requestHash)
            .update() == 1;
    }

    Optional<Saved> find(String key) {
        return jdbc.sql("select request_hash, status, location, body from idempotency_key where key = :key")
            .param("key", key)
            .query((rs, _) -> new Saved(rs.getString("request_hash"), rs.getObject("status", Integer.class),
                rs.getString("location"), rs.getString("body")))
            .optional();
    }

    void finish(String key, int status, String location, String body) {
        jdbc.sql("update idempotency_key set status = :status, location = :location, body = :body where key = :key")
            .param("key", key).param("status", status).param("location", location).param("body", body)
            .update();
    }

    void release(String key) {
        jdbc.sql("delete from idempotency_key where key = :key and status is null").param("key", key).update();
    }
}
