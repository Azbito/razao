package dev.azbito.razao.fiscal;

import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/**
 * Notas que ainda esperam resposta da SEFAZ (autorização ou cancelamento). Elas mudam os valores do
 * mês, então ele não fecha antes. Quem sabe delas é a emissão, que implementa esta porta.
 */
public interface PendingInvoices {

    /** @throws dev.azbito.razao.platform.errors.BusinessRuleException APU-008 se houver alguma */
    void requireNone(List<UUID> companyIds, YearMonth period);
}
