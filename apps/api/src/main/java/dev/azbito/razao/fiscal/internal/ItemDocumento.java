package dev.azbito.razao.fiscal.internal;

import java.math.BigDecimal;
import java.util.UUID;

import dev.azbito.razao.fiscal.internal.calculadora.ResultadoCalculo.ItemCalculado;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "item_documento")
class ItemDocumento {

    @Id
    private UUID id;

    @Column(name = "escritorio_id", nullable = false, updatable = false)
    private UUID escritorioId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "documento_id", nullable = false, updatable = false)
    private DocumentoFiscal documento;

    private int numero;
    private String descricao;
    private String ncm;
    private String nbs;
    private String cst;

    @Column(name = "c_class_trib")
    private String cClassTrib;

    private BigDecimal quantidade;
    private String unidade;
    private BigDecimal valor;

    @Column(name = "base_calculo")
    private BigDecimal baseCalculo;

    @Column(name = "aliquota_cbs")
    private BigDecimal aliquotaCbs;
    private BigDecimal cbs;

    @Column(name = "aliquota_ibs_uf")
    private BigDecimal aliquotaIbsUf;
    @Column(name = "ibs_uf")
    private BigDecimal ibsUf;

    @Column(name = "aliquota_ibs_mun")
    private BigDecimal aliquotaIbsMunicipio;
    @Column(name = "ibs_mun")
    private BigDecimal ibsMunicipio;

    @Column(name = "imposto_seletivo")
    private BigDecimal impostoSeletivo;

    @Column(name = "memoria_calculo")
    private String memoriaCalculo;

    protected ItemDocumento() {
    }

    ItemDocumento(DocumentoFiscal documento, UUID escritorioId, NovoDocumento.Item entrada, int numero, ItemCalculado calculado) {
        this.id = UUID.randomUUID();
        this.documento = documento;
        this.escritorioId = escritorioId;
        this.numero = numero;
        this.descricao = entrada.descricao();
        this.ncm = entrada.ncm();
        this.nbs = entrada.nbs();
        this.cst = entrada.cst();
        this.cClassTrib = entrada.cClassTrib();
        this.quantidade = entrada.quantidade();
        this.unidade = entrada.unidade();
        this.valor = entrada.valor();
        this.baseCalculo = calculado.baseCalculo();
        this.aliquotaCbs = calculado.aliquotaCbs();
        this.cbs = calculado.cbs();
        this.aliquotaIbsUf = calculado.aliquotaIbsUf();
        this.ibsUf = calculado.ibsUf();
        this.aliquotaIbsMunicipio = calculado.aliquotaIbsMunicipio();
        this.ibsMunicipio = calculado.ibsMunicipio();
        this.impostoSeletivo = calculado.impostoSeletivo();
        this.memoriaCalculo = calculado.memoriaCalculo();
    }

    DocumentoView.ItemView view() {
        return new DocumentoView.ItemView(numero, descricao, ncm, nbs, cst, cClassTrib, quantidade, unidade, valor,
            baseCalculo, aliquotaCbs, cbs, aliquotaIbsUf, ibsUf, aliquotaIbsMunicipio, ibsMunicipio,
            impostoSeletivo, memoriaCalculo);
    }
}
