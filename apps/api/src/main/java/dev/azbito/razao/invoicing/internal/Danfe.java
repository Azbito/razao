package dev.azbito.razao.invoicing.internal;

import java.util.UUID;

import dev.azbito.razao.invoicing.internal.nfe.DanfeRenderer;
import dev.azbito.razao.invoicing.internal.nfe.DanfeRenderer.Mark;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** O PDF é refeito a cada pedido a partir do XML guardado: nunca fica diferente dele. */
@Component
class Danfe {

    private final InvoiceRepository invoices;
    private final TransactionTemplate transaction;

    Danfe(InvoiceRepository invoices, TransactionTemplate transaction) {
        this.invoices = invoices;
        this.transaction = transaction;
    }

    record File(String name, byte[] content) {
    }

    File of(UUID invoiceId) {
        var source = transaction.execute(_ -> {
            var invoice = invoices.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMI_005, invoiceId));
            return new Source(invoice.key().value(), invoice.xml(), mark(invoice));
        });
        return new File(source.key() + ".pdf", DanfeRenderer.render(source.xml(), source.mark()));
    }

    private static Mark mark(Invoice invoice) {
        return switch (invoice.status()) {
            case CANCELLED -> Mark.CANCELLED;
            case PENDING, REJECTED -> Mark.NOT_AUTHORIZED;
            case AUTHORIZED, CANCELLING -> invoice.environment() == Environment.TEST ? Mark.TEST : Mark.NONE;
        };
    }

    private record Source(String key, String xml, Mark mark) {
    }
}
