package dev.azbito.razao.fiscal;

import java.time.YearMonth;
import java.util.UUID;

/**
 * Mês fechado não recebe registro. Quem sabe se o mês está fechado é o módulo de apuração, que
 * implementa esta porta; ela fica aqui para o fiscal não depender dele.
 * <p>
 * Os métodos seguram uma trava compartilhada até o fim da transação: o fechamento, que pede a
 * exclusiva, espera os registros em andamento e conta todos.
 */
public interface PeriodGuard {

    /** @throws dev.azbito.razao.platform.errors.BusinessRuleException APU-004 se o mês estiver fechado */
    void requireOpen(UUID companyId, YearMonth period);

    /** O próprio mês ou, se estiver fechado, o primeiro depois do último fechamento. */
    YearMonth firstOpenFrom(UUID companyId, YearMonth period);
}
