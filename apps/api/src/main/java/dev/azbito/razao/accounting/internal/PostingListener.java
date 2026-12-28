package dev.azbito.razao.accounting.internal;

import dev.azbito.razao.fiscal.PurchaseCreditChanged;
import dev.azbito.razao.fiscal.TaxDocumentCancelled;
import dev.azbito.razao.fiscal.TaxDocumentRegistered;
import dev.azbito.razao.platform.tenancy.TenantContext;
import dev.azbito.razao.taxperiod.TaxPeriodClosed;
import dev.azbito.razao.taxperiod.TaxPeriodReopened;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Consome os eventos depois do commit, em outra thread.
 * <p>
 * Não usa {@code @ApplicationModuleListener} de propósito: ele abre a transação antes do
 * método rodar, e a conexão seria obtida sem tenant (o RLS bloquearia tudo). Aqui o tenant é
 * ligado primeiro, a partir do próprio evento, e só depois o serviço transacional é chamado.
 * Se lançar exceção, a publicação fica pendente no outbox e é reenviada.
 */
@Component
class PostingListener {

    private final PostingService posting;

    PostingListener(PostingService posting) {
        this.posting = posting;
    }

    @Async
    @TransactionalEventListener
    public void on(TaxDocumentRegistered event) {
        TenantContext.run(event.tenantId(), () -> posting.postDocument(event));
    }

    @Async
    @TransactionalEventListener
    public void on(TaxPeriodClosed event) {
        TenantContext.run(event.tenantId(), () -> posting.postClosing(event));
    }

    @Async
    @TransactionalEventListener
    public void on(TaxPeriodReopened event) {
        TenantContext.run(event.closing().tenantId(), () -> posting.reverseClosing(event));
    }

    @Async
    @TransactionalEventListener
    public void on(TaxDocumentCancelled event) {
        TenantContext.run(event.tenantId(), () -> posting.reverseDocument(event));
    }

    @Async
    @TransactionalEventListener
    public void on(PurchaseCreditChanged event) {
        TenantContext.run(event.tenantId(), () -> posting.postCredit(event));
    }
}
