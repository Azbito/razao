package dev.azbito.razao.plataforma.mensageria;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.modulith.events.IncompleteEventPublications;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Reenvia publicações de eventos que ficaram pendentes no outbox (listener lançou exceção,
 * banco caiu no meio, pod morreu). Como todo listener é idempotente, reenviar a mesma
 * publicação de mais de uma réplica não duplica lançamento nem apuração.
 */
@Component
@ConditionalOnProperty(name = "razao.eventos.reenvio.habilitado", havingValue = "true", matchIfMissing = true)
class ReenvioDeEventos {

    private static final Logger log = LoggerFactory.getLogger(ReenvioDeEventos.class);

    private final IncompleteEventPublications pendentes;
    private final Duration idadeMinima;

    ReenvioDeEventos(IncompleteEventPublications pendentes,
                     @Value("${razao.eventos.reenvio.idade-minima:PT2M}") Duration idadeMinima) {
        this.pendentes = pendentes;
        this.idadeMinima = idadeMinima;
    }

    @Scheduled(fixedDelayString = "${razao.eventos.reenvio.intervalo:PT1M}", initialDelayString = "PT1M")
    void reenviar() {
        log.debug("Reenviando publicações pendentes há mais de {}", idadeMinima);
        pendentes.resubmitIncompletePublicationsOlderThan(idadeMinima);
    }
}
