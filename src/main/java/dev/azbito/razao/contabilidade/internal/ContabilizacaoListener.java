package dev.azbito.razao.contabilidade.internal;

import dev.azbito.razao.apuracao.ApuracaoFechada;
import dev.azbito.razao.fiscal.DocumentoFiscalRegistrado;
import dev.azbito.razao.plataforma.tenancy.TenantContext;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Mesmo padrão do {@code ApuracaoListener}: liga o tenant e só depois abre a transação. */
@Component
class ContabilizacaoListener {

    private final Contabilizacao contabilizacao;

    ContabilizacaoListener(Contabilizacao contabilizacao) {
        this.contabilizacao = contabilizacao;
    }

    @Async
    @TransactionalEventListener
    public void on(DocumentoFiscalRegistrado evento) {
        TenantContext.executar(evento.escritorioId(), () -> contabilizacao.contabilizarDocumento(evento));
    }

    @Async
    @TransactionalEventListener
    public void on(ApuracaoFechada evento) {
        TenantContext.executar(evento.escritorioId(), () -> contabilizacao.contabilizarFechamento(evento));
    }
}
