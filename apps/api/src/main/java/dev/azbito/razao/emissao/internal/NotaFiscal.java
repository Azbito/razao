package dev.azbito.razao.emissao.internal;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.LocalDate;
import java.util.UUID;

import dev.azbito.razao.emissao.internal.nfe.NotaPreparada;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Ambiente;
import dev.azbito.razao.emissao.internal.nfe.AutorizadorNfe;
import dev.azbito.razao.fiscal.TotaisTributos;
import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** NF-e autorizada. Imutável (o banco só concede SELECT e INSERT). */
@Entity
@Table(name = "nota_fiscal")
class NotaFiscal {

    @Id
    private UUID id;
    @Column(name = "escritorio_id", updatable = false)
    private UUID escritorioId;
    @Column(name = "empresa_id", updatable = false)
    private UUID empresaId;
    @Column(name = "documento_fiscal_id", updatable = false)
    private UUID documentoFiscalId;
    @Column(name = "perfil_id", updatable = false)
    private UUID perfilId;
    private int serie;
    private int numero;
    @Column(name = "chave_acesso")
    private String chaveAcesso;
    @Column(name = "emitida_em")
    private OffsetDateTime emitidaEm;
    private LocalDate competencia;
    @Enumerated(EnumType.STRING)
    private Ambiente ambiente;
    private String status;
    @Column(name = "destinatario_documento")
    private String destinatarioDocumento;
    @Column(name = "destinatario_nome")
    private String destinatarioNome;
    @Column(name = "valor_total")
    private BigDecimal valorTotal;
    private BigDecimal cbs;
    private BigDecimal ibs;
    private String protocolo;
    @Column(name = "autorizada_em")
    private OffsetDateTime autorizadaEm;
    @Basic(fetch = FetchType.LAZY)
    private String xml;

    protected NotaFiscal() {
    }

    static NotaFiscal autorizada(UUID escritorioId, UUID empresaId, UUID perfilId, UUID documentoFiscalId,
                                 NotaPreparada nota, BigDecimal valorTotal, TotaisTributos tributos,
                                 AutorizadorNfe.Retorno retorno) {
        var n = new NotaFiscal();
        n.id = UUID.randomUUID();
        n.escritorioId = escritorioId;
        n.empresaId = empresaId;
        n.perfilId = perfilId;
        n.documentoFiscalId = documentoFiscalId;
        n.serie = nota.serie();
        n.numero = nota.numero();
        n.chaveAcesso = nota.chave().valor();
        n.emitidaEm = nota.emitidaEm();
        n.competencia = YearMonth.from(nota.emitidaEm()).atDay(1);
        n.ambiente = nota.ambiente();
        n.status = "AUTORIZADA";
        var d = nota.destinatario();
        n.destinatarioDocumento = d.cnpj() != null ? d.cnpj() : d.cpf();
        n.destinatarioNome = d.nome();
        n.valorTotal = valorTotal;
        n.cbs = tributos.cbs();
        n.ibs = tributos.ibs();
        n.protocolo = retorno.protocolo();
        n.autorizadaEm = retorno.recebidaEm();
        n.xml = retorno.xmlAutorizado();
        return n;
    }

    String xml() {
        return xml;
    }

    String chaveAcesso() {
        return chaveAcesso;
    }

    NotaFiscalView view() {
        return new NotaFiscalView(id, empresaId, perfilId, documentoFiscalId, serie, numero, chaveAcesso, emitidaEm,
            YearMonth.from(competencia), ambiente, status, new NotaFiscalView.Destinatario(destinatarioDocumento, destinatarioNome),
            valorTotal, cbs, ibs, protocolo, autorizadaEm);
    }

    /**
     * @param documentoFiscalId o mesmo documento em {@code /api/documents/{id}}, com os tributos por item
     */
    record NotaFiscalView(
        UUID id,
        UUID empresaId,
        UUID perfilId,
        UUID documentoFiscalId,
        int serie,
        int numero,
        String chaveAcesso,
        OffsetDateTime emitidaEm,
        YearMonth competencia,
        Ambiente ambiente,
        String status,
        Destinatario destinatario,
        BigDecimal valorTotal,
        BigDecimal cbs,
        BigDecimal ibs,
        String protocolo,
        OffsetDateTime autorizadaEm) {

        record Destinatario(String documento, String nome) {
        }
    }
}
