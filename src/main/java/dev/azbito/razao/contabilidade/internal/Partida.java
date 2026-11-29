package dev.azbito.razao.contabilidade.internal;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "partida")
class Partida {

    @Id
    private UUID id;

    @Column(name = "escritorio_id", nullable = false, updatable = false)
    private UUID escritorioId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lancamento_id", nullable = false, updatable = false)
    private Lancamento lancamento;

    @Column(name = "conta_codigo", nullable = false, updatable = false)
    private String conta;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 1)
    private TipoPartida tipo;

    @Column(nullable = false, updatable = false)
    private BigDecimal valor;

    protected Partida() {
    }

    Partida(Lancamento lancamento, UUID escritorioId, NovaPartida p) {
        this.id = UUID.randomUUID();
        this.lancamento = lancamento;
        this.escritorioId = escritorioId;
        this.conta = p.conta();
        this.tipo = p.tipo();
        this.valor = p.valor();
    }

    String conta() {
        return conta;
    }

    TipoPartida tipo() {
        return tipo;
    }

    BigDecimal valor() {
        return valor;
    }
}
