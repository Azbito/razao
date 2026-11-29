package dev.azbito.razao.emissao.internal;

import java.util.UUID;

import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Ambiente;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "configuracao_emissao")
class ConfiguracaoEmissao {

    @Id
    @Column(name = "empresa_id")
    private UUID empresaId;

    @Column(name = "escritorio_id", nullable = false, updatable = false)
    private UUID escritorioId;

    @Column(name = "perfil_padrao_id")
    private UUID perfilPadraoId;

    @Column(name = "inscricao_estadual")
    private String inscricaoEstadual;

    private String logradouro;
    @Column(name = "numero_endereco")
    private String numeroEndereco;
    private String complemento;
    private String bairro;
    private String municipio;
    private String cep;

    private int serie;

    @Column(name = "proximo_numero")
    private int proximoNumero;

    @Enumerated(EnumType.STRING)
    private Ambiente ambiente;

    @Version
    private Long versao;

    protected ConfiguracaoEmissao() {
    }

    static ConfiguracaoEmissao nova(UUID empresaId, UUID escritorioId) {
        var c = new ConfiguracaoEmissao();
        c.empresaId = empresaId;
        c.escritorioId = escritorioId;
        c.proximoNumero = 1;
        return c;
    }

    void atualizar(DadosConfiguracao d) {
        perfilPadraoId = d.perfilPadraoId();
        inscricaoEstadual = d.inscricaoEstadual();
        logradouro = d.endereco().logradouro().strip();
        numeroEndereco = d.endereco().numero().strip();
        complemento = d.endereco().complemento();
        bairro = d.endereco().bairro().strip();
        municipio = d.endereco().municipio().strip();
        cep = d.endereco().cep();
        serie = d.serie();
        if (d.proximoNumero() != null) {
            proximoNumero = d.proximoNumero();
        }
        ambiente = d.ambiente();
    }

    /** Só depois da autorização: nota rejeitada não consome número. */
    void avancarNumero() {
        proximoNumero++;
    }

    UUID empresaId() {
        return empresaId;
    }

    UUID perfilPadraoId() {
        return perfilPadraoId;
    }

    String inscricaoEstadual() {
        return inscricaoEstadual;
    }

    DadosConfiguracao.Endereco endereco() {
        return new DadosConfiguracao.Endereco(logradouro, numeroEndereco, complemento, bairro, municipio, cep);
    }

    int serie() {
        return serie;
    }

    int proximoNumero() {
        return proximoNumero;
    }

    Ambiente ambiente() {
        return ambiente;
    }

    DadosConfiguracao view() {
        return new DadosConfiguracao(perfilPadraoId, inscricaoEstadual, endereco(), serie, proximoNumero, ambiente);
    }
}
