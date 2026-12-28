package dev.azbito.razao.fiscal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Crédito de uma compra confirmado, ou confirmação desfeita ({@code confirmed} falso).
 *
 * @param confirmationId um por confirmação: desfazer e confirmar de novo gera outro lançamento
 */
public record PurchaseCreditChanged(UUID documentId, UUID confirmationId, UUID tenantId, UUID companyId, String number,
                                    LocalDate on, BigDecimal cbs, BigDecimal ibs, boolean confirmed) {
}
