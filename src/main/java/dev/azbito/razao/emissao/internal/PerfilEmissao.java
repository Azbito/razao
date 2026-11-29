package dev.azbito.razao.emissao.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "perfil_emissao")
class PerfilEmissao {

    @Id
    private UUID id;

    @Column(name = "escritorio_id", nullable = false, updatable = false)
    private UUID escritorioId;

    private String nome;
    private boolean padrao;
    @Column(name = "natureza_operacao")
    private String naturezaOperacao;
    @Column(name = "cfop_interno")
    private String cfopInterno;
    @Column(name = "cfop_interestadual")
    private String cfopInterestadual;
    private int finalidade;
    @Column(name = "consumidor_final")
    private boolean consumidorFinal;
    private int presenca;
    @Column(name = "modalidade_frete")
    private int modalidadeFrete;
    @Column(name = "forma_pagamento")
    private String formaPagamento;
    @Column(name = "unidade_padrao")
    private String unidadePadrao;
    @Column(name = "origem_mercadoria")
    private int origemMercadoria;
    @Column(name = "icms_cst")
    private String icmsCst;
    @Column(name = "icms_aliquota_interna")
    private BigDecimal icmsAliquotaInterna;
    @Column(name = "icms_aliquota_interestadual")
    private BigDecimal icmsAliquotaInterestadual;
    @Column(name = "pis_cst")
    private String pisCst;
    @Column(name = "pis_aliquota")
    private BigDecimal pisAliquota;
    @Column(name = "cofins_cst")
    private String cofinsCst;
    @Column(name = "cofins_aliquota")
    private BigDecimal cofinsAliquota;
    @Column(name = "ibs_cbs_cst")
    private String ibsCbsCst;
    @Column(name = "c_class_trib")
    private String cClassTrib;
    @Column(name = "informacoes_complementares")
    private String informacoesComplementares;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @Version
    private Long versao;

    protected PerfilEmissao() {
    }

    static PerfilEmissao criar(UUID escritorioId, DadosPerfil dados) {
        var p = new PerfilEmissao();
        p.id = UUID.randomUUID();
        p.escritorioId = escritorioId;
        p.criadoEm = Instant.now();
        p.atualizar(dados);
        return p;
    }

    void atualizar(DadosPerfil d) {
        nome = d.nome().strip();
        padrao = d.padraoDoEscritorio();
        naturezaOperacao = d.naturezaOperacao().strip();
        cfopInterno = d.cfopInterno();
        cfopInterestadual = d.cfopInterestadual();
        finalidade = d.finalidade();
        consumidorFinal = d.consumidorFinal();
        presenca = Integer.parseInt(d.presenca());
        modalidadeFrete = Integer.parseInt(d.modalidadeFrete());
        formaPagamento = d.formaPagamento();
        unidadePadrao = d.unidadePadrao();
        origemMercadoria = d.origemMercadoria();
        icmsCst = d.icms().cst();
        boolean icmsTributado = "00".equals(icmsCst);
        icmsAliquotaInterna = icmsTributado ? d.icms().aliquotaInterna() : null;
        icmsAliquotaInterestadual = icmsTributado ? d.icms().aliquotaInterestadual() : null;
        pisCst = d.pis().cst();
        pisAliquota = tributada(pisCst) ? d.pis().aliquota() : null;
        cofinsCst = d.cofins().cst();
        cofinsAliquota = tributada(cofinsCst) ? d.cofins().aliquota() : null;
        ibsCbsCst = d.ibsCbs().cst();
        cClassTrib = d.ibsCbs().cClassTrib();
        informacoesComplementares = d.informacoesComplementares();
    }

    private static boolean tributada(String cst) {
        return "01".equals(cst) || "02".equals(cst);
    }

    UUID id() {
        return id;
    }

    String nome() {
        return nome;
    }

    boolean padrao() {
        return padrao;
    }

    String naturezaOperacao() {
        return naturezaOperacao;
    }

    String cfop(boolean interestadual) {
        return interestadual ? cfopInterestadual : cfopInterno;
    }

    int finalidade() {
        return finalidade;
    }

    boolean consumidorFinal() {
        return consumidorFinal;
    }

    int presenca() {
        return presenca;
    }

    int modalidadeFrete() {
        return modalidadeFrete;
    }

    String formaPagamento() {
        return formaPagamento;
    }

    String unidadePadrao() {
        return unidadePadrao;
    }

    int origemMercadoria() {
        return origemMercadoria;
    }

    String icmsCst() {
        return icmsCst;
    }

    BigDecimal icmsAliquota(boolean interestadual) {
        return interestadual ? icmsAliquotaInterestadual : icmsAliquotaInterna;
    }

    String pisCst() {
        return pisCst;
    }

    BigDecimal pisAliquota() {
        return pisAliquota;
    }

    String cofinsCst() {
        return cofinsCst;
    }

    BigDecimal cofinsAliquota() {
        return cofinsAliquota;
    }

    String ibsCbsCst() {
        return ibsCbsCst;
    }

    String cClassTrib() {
        return cClassTrib;
    }

    String informacoesComplementares() {
        return informacoesComplementares;
    }

    PerfilView view() {
        return new PerfilView(id, new DadosPerfil(nome, padrao, naturezaOperacao, cfopInterno, cfopInterestadual,
            finalidade, consumidorFinal, String.valueOf(presenca), String.valueOf(modalidadeFrete), formaPagamento,
            unidadePadrao, origemMercadoria,
            new DadosPerfil.Icms(icmsCst, icmsAliquotaInterna, icmsAliquotaInterestadual),
            new DadosPerfil.Contribuicao(pisCst, pisAliquota),
            new DadosPerfil.Contribuicao(cofinsCst, cofinsAliquota),
            new DadosPerfil.IbsCbs(ibsCbsCst, cClassTrib),
            informacoesComplementares));
    }

    /** {@code @JsonUnwrapped}: o JSON de saída é o mesmo da entrada, mais o {@code id}. */
    record PerfilView(UUID id, @com.fasterxml.jackson.annotation.JsonUnwrapped DadosPerfil perfil) {
    }
}
