package dev.azbito.razao.plataforma.tenancy;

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

    private static final ScopedValue<UUID> ESCRITORIO = ScopedValue.newInstance();

    private TenantContext() {
    }

    public static Optional<UUID> atual() {
        return ESCRITORIO.isBound() ? Optional.of(ESCRITORIO.get()) : Optional.empty();
    }

    public static UUID exigir() {
        return atual().orElseThrow(TenantAusenteException::new);
    }

    public static void executar(UUID escritorioId, Runnable acao) {
        ScopedValue.where(ESCRITORIO, escritorioId).run(acao);
    }

    public static <T, X extends Throwable> T chamar(UUID escritorioId, ScopedValue.CallableOp<? extends T, X> acao) throws X {
        return ScopedValue.where(ESCRITORIO, escritorioId).call(acao);
    }

    public static final class TenantAusenteException extends IllegalStateException {
        TenantAusenteException() {
            super("Nenhum escritório ligado à execução atual");
        }
    }
}
