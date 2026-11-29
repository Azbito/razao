package dev.azbito.razao.contabilidade.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.RegraDeNegocioException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import org.springframework.data.domain.Persistable;

/**
 * Lançamento contábil (aggregate root). Invariante: soma dos débitos = soma dos créditos.
 * <p>
 * Imutável: não existe update nem delete. Erro se corrige com estorno, que gera um lançamento
 * espelhado e preserva a trilha de auditoria, como manda a boa prática contábil.
 * O par (origem, origemId) é único no banco, o que torna o consumo de eventos idempotente.
 */
@Entity
@Table(name = "lancamento")
class Lancamento implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "escritorio_id", nullable = false, updatable = false)
    private UUID escritorioId;

    @Column(name = "empresa_id", nullable = false, updatable = false)
    private UUID empresaId;

    @Column(nullable = false, updatable = false)
    private LocalDate data;

    @Column(nullable = false, updatable = false)
    private String historico;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private OrigemLancamento origem;

    @Column(name = "origem_id", updatable = false)
    private UUID origemId;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @OneToMany(mappedBy = "lancamento", cascade = CascadeType.PERSIST)
    private List<Partida> partidas = new ArrayList<>();

    /** ID atribuído no código e sem @Version: diz ao Spring Data para usar persist (INSERT direto), não merge. */
    @Transient
    private boolean novo = true;

    protected Lancamento() {
    }

    @PostLoad
    @PostPersist
    void marcarPersistido() {
        novo = false;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return novo;
    }

    static Lancamento novo(UUID escritorioId, UUID empresaId, LocalDate data, String historico,
                           OrigemLancamento origem, UUID origemId, List<NovaPartida> novas) {
        var partidas = novas.stream().filter(p -> !p.zerada()).toList();
        validar(partidas);

        var l = new Lancamento();
        l.id = UUID.randomUUID();
        l.escritorioId = escritorioId;
        l.empresaId = empresaId;
        l.data = data;
        l.historico = historico;
        l.origem = origem;
        l.origemId = origem == OrigemLancamento.MANUAL ? l.id : origemId;
        l.criadoEm = Instant.now();
        partidas.forEach(p -> l.partidas.add(new Partida(l, escritorioId, p)));
        return l;
    }

    static void validar(List<NovaPartida> partidas) {
        if (partidas.size() < 2) {
            throw new RegraDeNegocioException(CodigoErro.CTB_003);
        }
        if (partidas.stream().anyMatch(p -> p.valor().signum() < 0)) {
            throw new RegraDeNegocioException(CodigoErro.CTB_004);
        }
        BigDecimal debitos = soma(partidas, TipoPartida.D);
        BigDecimal creditos = soma(partidas, TipoPartida.C);
        if (debitos.signum() == 0 || creditos.signum() == 0) {
            throw new RegraDeNegocioException(CodigoErro.CTB_005);
        }
        if (debitos.compareTo(creditos) != 0) {
            // Valores como texto: o MessageFormat formataria números conforme o idioma e cortaria os centavos.
            throw new RegraDeNegocioException(CodigoErro.CTB_002, debitos.toPlainString(), creditos.toPlainString());
        }
    }

    /** Gera o lançamento inverso. O original continua lá, como manda a trilha de auditoria. */
    Lancamento estornar(LocalDate data, String motivo) {
        if (origem == OrigemLancamento.ESTORNO) {
            throw new RegraDeNegocioException(CodigoErro.CTB_006);
        }
        var inversas = partidas.stream()
            .map(p -> new NovaPartida(p.conta(), p.tipo().inverso(), p.valor()))
            .toList();
        return novo(escritorioId, empresaId, data, "Estorno de " + id + ": " + motivo,
            OrigemLancamento.ESTORNO, id, inversas);
    }

    private static BigDecimal soma(List<NovaPartida> partidas, TipoPartida tipo) {
        return partidas.stream().filter(p -> p.tipo() == tipo).map(NovaPartida::valor)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    LancamentoView view() {
        return new LancamentoView(id, empresaId, data, historico, origem, origemId,
            partidas.stream().map(p -> new LancamentoView.PartidaView(p.conta(), p.tipo(), p.valor())).toList());
    }

    UUID id() {
        return id;
    }

    UUID empresaId() {
        return empresaId;
    }

    List<Partida> partidas() {
        return List.copyOf(partidas);
    }
}
