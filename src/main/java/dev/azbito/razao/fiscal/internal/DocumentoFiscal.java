package dev.azbito.razao.fiscal.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.fiscal.DocumentoFiscalRegistrado;
import dev.azbito.razao.fiscal.TipoOperacao;
import dev.azbito.razao.fiscal.TotaisTributos;
import dev.azbito.razao.fiscal.internal.calculadora.ResultadoCalculo;
import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.ErroDaAplicacao;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Documento fiscal imutável depois de registrado. Correção é feita por cancelamento e novo documento. */
@Entity
@Table(name = "documento_fiscal")
class DocumentoFiscal {

    @Id
    private UUID id;

    @Column(name = "escritorio_id", nullable = false, updatable = false)
    private UUID escritorioId;

    @Column(name = "empresa_id", nullable = false, updatable = false)
    private UUID empresaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoOperacao tipo;

    @Column(nullable = false)
    private String modelo;

    @Column(name = "chave_acesso", length = 44)
    private String chaveAcesso;

    @Column(nullable = false)
    private String numero;

    @Column(name = "emitido_em", nullable = false)
    private OffsetDateTime emitidoEm;

    @Column(nullable = false)
    private LocalDate competencia;

    @Column(name = "valor_operacao", nullable = false)
    private BigDecimal valorOperacao;

    @Column(nullable = false)
    private BigDecimal cbs;

    @Column(name = "ibs_uf", nullable = false)
    private BigDecimal ibsUf;

    @Column(name = "ibs_mun", nullable = false)
    private BigDecimal ibsMunicipio;

    @Column(name = "imposto_seletivo", nullable = false)
    private BigDecimal impostoSeletivo;

    @Column(name = "calculo_simulado", nullable = false)
    private boolean calculoSimulado;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @OneToMany(mappedBy = "documento", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("numero")
    private List<ItemDocumento> itens = new ArrayList<>();

    @Version
    private Long versao;

    protected DocumentoFiscal() {
    }

    static DocumentoFiscal registrar(UUID id, UUID escritorioId, UUID empresaId, NovoDocumento entrada, ResultadoCalculo calculo) {
        var doc = new DocumentoFiscal();
        doc.id = id;
        doc.escritorioId = escritorioId;
        doc.empresaId = empresaId;
        doc.tipo = entrada.tipo();
        doc.modelo = entrada.modelo();
        doc.chaveAcesso = entrada.chaveAcesso();
        doc.numero = entrada.numero();
        doc.emitidoEm = entrada.emitidoEm();
        doc.competencia = YearMonth.from(entrada.emitidoEm()).atDay(1);
        doc.calculoSimulado = calculo.simulado();
        doc.criadoEm = Instant.now();

        var totais = calculo.totais();
        doc.valorOperacao = totais.valorOperacao();
        doc.cbs = totais.cbs();
        doc.ibsUf = totais.ibsUf();
        doc.ibsMunicipio = totais.ibsMunicipio();
        doc.impostoSeletivo = totais.impostoSeletivo();

        for (int i = 0; i < entrada.itens().size(); i++) {
            int numero = i + 1;
            var calculado = calculo.item(numero)
                .orElseThrow(() -> new ErroDaAplicacao(CodigoErro.FIS_006, numero));
            doc.itens.add(new ItemDocumento(doc, escritorioId, entrada.itens().get(i), numero, calculado));
        }
        return doc;
    }

    UUID id() {
        return id;
    }

    DocumentoFiscalRegistrado eventoRegistrado() {
        return new DocumentoFiscalRegistrado(id, escritorioId, empresaId, tipo, numero,
            emitidoEm.toLocalDate(), YearMonth.from(competencia), totais(), calculoSimulado);
    }

    TotaisTributos totais() {
        return new TotaisTributos(valorOperacao, cbs, ibsUf, ibsMunicipio, impostoSeletivo);
    }

    DocumentoView view(boolean comItens) {
        var t = totais();
        return new DocumentoView(id, empresaId, tipo, modelo, chaveAcesso, numero, emitidoEm,
            YearMonth.from(competencia), t.valorOperacao(), t.cbs(), t.ibsUf(), t.ibsMunicipio(),
            t.impostoSeletivo(), t.valorTotal(), calculoSimulado,
            comItens ? itens.stream().map(ItemDocumento::view).toList() : null);
    }
}
