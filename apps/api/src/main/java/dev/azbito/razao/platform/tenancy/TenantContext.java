package dev.azbito.razao.platform.tenancy;

import java.util.Optional;
import java.util.UUID;

/**
 * Escritório (tenant) da execução atual.
 * <p>
 * Usa {@link ScopedValue} (Java 25) em vez de {@code ThreadLocal}: o valor só existe dentro do
 * escopo em que foi ligado, não vaza entre requisições quando a thread volta ao pool e é barato
 * com virtual threads. Código assíncrono (listeners de eventos) liga o tenant explicitamente a
 * partir do próprio evento.
 */
public final class TenantContext {

    private static final ScopedValue<UUID> TENANT = ScopedValue.newInstance();
    private static final ScopedValue<Actor> ACTOR = ScopedValue.newInstance();

    /** Quem está fazendo a operação. Vai para a sessão do banco, que grava a trilha de auditoria. */
    public record Actor(String id, String name, String email, boolean system, boolean officeAdmin) {

        /** Evento, tarefa agendada: ninguém clicou. As permissões de usuário não se aplicam. */
        public static final Actor SYSTEM = new Actor("", "system", null, true, false);

        public static Actor user(String id, String name, String email, boolean officeAdmin) {
            return new Actor(id, name, email, false, officeAdmin);
        }
    }

    private TenantContext() {
    }

    public static Optional<UUID> current() {
        return TENANT.isBound() ? Optional.of(TENANT.get()) : Optional.empty();
    }

    public static UUID require() {
        return current().orElseThrow(MissingTenantException::new);
    }

    public static Actor actor() {
        return ACTOR.isBound() ? ACTOR.get() : Actor.SYSTEM;
    }

    public static void run(UUID tenantId, Runnable action) {
        ScopedValue.where(TENANT, tenantId).run(action);
    }

    public static <T, X extends Throwable> T call(UUID tenantId, Actor actor,
                                                    ScopedValue.CallableOp<? extends T, X> action) throws X {
        return ScopedValue.where(TENANT, tenantId).where(ACTOR, actor).call(action);
    }

    public static final class MissingTenantException extends IllegalStateException {
        MissingTenantException() {
            super("Nenhum escritório ligado à execução atual");
        }
    }
}
