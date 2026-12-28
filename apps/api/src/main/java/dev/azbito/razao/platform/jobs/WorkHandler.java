package dev.azbito.razao.platform.jobs;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/** Sabe terminar um tipo de trabalho da fila. Precisa ser idempotente: o mesmo registro pode ser entregue duas vezes. */
public interface WorkHandler {

    String kind();

    /**
     * Roda com o escritório do registro ligado e fora de transação.
     *
     * @param attempt começa em 1
     * @return vazio quando terminou; senão, quanto esperar até a próxima tentativa
     */
    Optional<Duration> run(UUID recordId, int attempt);
}
