package dev.azbito.razao.apuracao.internal;

import dev.azbito.razao.fiscal.DocumentoFiscalRegistrado;
import dev.azbito.razao.plataforma.tenancy.TenantContext;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Consome o evento depois do commit, em outra thread.
 * <p>
 * Não usa {@code @ApplicationModuleListener} de propósito: ele abre a transação antes do
 * método rodar, e a conexão seria obtida sem tenant (o RLS bloquearia tudo). Aqui o tenant é
 * ligado primeiro, a partir do próprio evento, e só depois o serviço transacional é chamado.
 * O registro de publicações do Spring Modulith continua valendo: se lançar exceção, a
 * publicação fica pendente e é reenviada.
 */
@Component
class ApuracaoListener {

    private final ApuracaoService servico;

    ApuracaoListener(ApuracaoService servico) {
        this.servico = servico;
    }

    @Async
    @TransactionalEventListener
    public void on(DocumentoFiscalRegistrado evento) {
        TenantContext.executar(evento.escritorioId(), () -> servico.registrarDocumento(evento));
    }
}
