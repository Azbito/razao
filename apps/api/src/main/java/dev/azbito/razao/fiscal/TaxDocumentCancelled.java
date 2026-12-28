package dev.azbito.razao.fiscal;

import java.util.UUID;

import dev.azbito.razao.platform.messaging.Topics;
import org.springframework.modulith.events.Externalized;

/** Documento cancelado: sai da apuração na hora, e a contabilidade estorna o que lançou por ele. */
@Externalized(Topics.DOCUMENT_CANCELLED + "::#{#this.companyId().toString()}")
public record TaxDocumentCancelled(UUID documentId, UUID tenantId, UUID companyId, String number, String reason,
                                   UUID creditConfirmationId) {
}
