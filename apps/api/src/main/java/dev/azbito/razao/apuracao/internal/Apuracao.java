package dev.azbito.razao.apuracao.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import dev.azbito.razao.apuracao.ApuracaoFechada;
import dev.azbito.razao.fiscal.TipoOperacao;
import dev.azbito.razao.fiscal.TotaisTributos;
import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.RegraDeNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Apuração de uma empresa numa competência.
 * <p>
 * CBS e IBS são não cumulativos: o tributo pago na compra vira crédito para abater o tributo
 * devido na venda. Se o crédito passa do débito, o saldo credor vai para a próxima competência.
 * O Imposto Seletivo não gera crédito.
 */
@Entity
@Table(name = "apuracao")
class Apuracao {

    enum Status { ABERTA, FECHADA }

    @Id
    private UUID id;

    @Column(name = "escritorio_id", nullable = false, updatable = false)
    private UUID escritorioId;

    @Column(name = "empresa_id", nullable = false, updatable = false)
    private UUID empresaId;

    @Column(nullable = false, updatable = false)
    private LocalDate competencia;

    @Column(name = "debito_cbs", nullable = false)
    private BigDecimal debitoCbs = BigDecimal.ZERO;

    @Column(name = "credito_cbs", nullable = false)
    private BigDecimal creditoCbs = BigDecimal.ZERO;

    @Column(name = "debito_ibs", nullable = false)
    private BigDecimal debitoIbs = BigDecimal.ZERO;

    @Column(name = "credito_ibs", nullable = false)
    private BigDecimal creditoIbs = BigDecimal.ZERO;

    @Column(name = "imposto_seletivo", nullable = false)
    private BigDecimal impostoSeletivo = BigDecimal.ZERO;

    @Column(name = "credito_anterior_cbs", nullable = false)
    private BigDecimal creditoAnteriorCbs = BigDecimal.ZERO;

    @Column(name = "credito_anterior_ibs", nullable = false)
    private BigDecimal creditoAnteriorIbs = BigDecimal.ZERO;

    @Column(name = "qtd_documentos", nullable = false)
    private int quantidadeDocumentos;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.ABERTA;

    @Column(name = "fechada_em")
    private Instant fechadaEm;

    @Version
    private Long versao;

    protected Apuracao() {
    }

    /** Usado só em testes de unidade; em produção a linha é criada por INSERT ... ON CONFLICT. */
    static Apuracao nova(UUID escritorioId, UUID empresaId, YearMonth competencia,
                         BigDecimal creditoAnteriorCbs, BigDecimal creditoAnteriorIbs) {
        var a = new Apuracao();
        a.id = UUID.randomUUID();
        a.escritorioId = escritorioId;
        a.empresaId = empresaId;
        a.competencia = competencia.atDay(1);
        a.creditoAnteriorCbs = creditoAnteriorCbs;
        a.creditoAnteriorIbs = creditoAnteriorIbs;
        return a;
    }

    void registrar(TipoOperacao tipo, TotaisTributos totais) {
        exigirAberta();
        switch (tipo) {
            case SAIDA -> {
                debitoCbs = debitoCbs.add(totais.cbs());
                debitoIbs = debitoIbs.add(totais.ibs());
                impostoSeletivo = impostoSeletivo.add(totais.impostoSeletivo());
            }
            case ENTRADA -> {
                creditoCbs = creditoCbs.add(totais.cbs());
                creditoIbs = creditoIbs.add(totais.ibs());
            }
        }
        quantidadeDocumentos++;
    }

    ApuracaoFechada fechar() {
        exigirAberta();
        status = Status.FECHADA;
        fechadaEm = Instant.now();
        return new ApuracaoFechada(id, escritorioId, empresaId, YearMonth.from(competencia),
            debitoCbs, creditoCbs, debitoIbs, creditoIbs, impostoSeletivo,
            cbsARecolher(), ibsARecolher(), saldoCredorCbs(), saldoCredorIbs());
    }

    BigDecimal cbsARecolher() {
        return positivo(debitoCbs.subtract(creditoCbs).subtract(creditoAnteriorCbs));
    }

    BigDecimal ibsARecolher() {
        return positivo(debitoIbs.subtract(creditoIbs).subtract(creditoAnteriorIbs));
    }

    BigDecimal saldoCredorCbs() {
        return positivo(creditoCbs.add(creditoAnteriorCbs).subtract(debitoCbs));
    }

    BigDecimal saldoCredorIbs() {
        return positivo(creditoIbs.add(creditoAnteriorIbs).subtract(debitoIbs));
    }

    /** Quando a competência anterior fecha depois desta já ter sido aberta. */
    void atualizarCreditoAnterior(BigDecimal cbs, BigDecimal ibs) {
        exigirAberta();
        creditoAnteriorCbs = cbs;
        creditoAnteriorIbs = ibs;
    }

    UUID id() {
        return id;
    }

    YearMonth competencia() {
        return YearMonth.from(competencia);
    }

    boolean fechada() {
        return status == Status.FECHADA;
    }

    private void exigirAberta() {
        if (fechada()) {
            throw new RegraDeNegocioException(CodigoErro.APU_002, YearMonth.from(competencia).toString());
        }
    }

    private static BigDecimal positivo(BigDecimal v) {
        return v.signum() > 0 ? v : BigDecimal.ZERO.setScale(2);
    }

    ApuracaoView view() {
        return new ApuracaoView(id, empresaId, YearMonth.from(competencia), status.name(), quantidadeDocumentos,
            debitoCbs, creditoCbs, creditoAnteriorCbs, cbsARecolher(), saldoCredorCbs(),
            debitoIbs, creditoIbs, creditoAnteriorIbs, ibsARecolher(), saldoCredorIbs(),
            impostoSeletivo, fechadaEm);
    }
}
