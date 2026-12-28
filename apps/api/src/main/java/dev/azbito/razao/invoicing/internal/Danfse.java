package dev.azbito.razao.invoicing.internal;

import java.util.UUID;

import dev.azbito.razao.invoicing.internal.ServiceInvoice.Status;
import dev.azbito.razao.invoicing.internal.nfse.DanfseRenderer;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** O PDF da NFS-e é refeito a cada pedido a partir do XML guardado. */
@Component
class Danfse {

    private final ServiceInvoiceRepository invoices;
    private final TransactionTemplate transaction;

    Danfse(ServiceInvoiceRepository invoices, TransactionTemplate transaction) {
        this.invoices = invoices;
        this.transaction = transaction;
    }

    private record Source(String key, String xml, boolean cancelled) {
    }

    Danfe.File of(UUID invoiceId) {
        var source = transaction.execute(_ -> {
            var invoice = invoices.findById(invoiceId).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.NFS_001, invoiceId));
            if (invoice.accessKey() == null) {
                throw new BusinessRuleException(ErrorCode.NFS_016);
            }
            return new Source(invoice.accessKey(), invoice.xml(), invoice.status() == Status.CANCELLED);
        });
        return new Danfe.File("NFS" + source.key() + ".pdf", DanfseRenderer.render(source.xml(), source.cancelled()));
    }
}
