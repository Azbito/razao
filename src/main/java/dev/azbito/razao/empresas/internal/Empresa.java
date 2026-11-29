package dev.azbito.razao.empresas.internal;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.empresas.Cnpj;
import dev.azbito.razao.empresas.DadosEmpresa;
import dev.azbito.razao.empresas.Regime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "empresa")
class Empresa {

    @Id
    private UUID id;

    @Column(name = "escritorio_id", nullable = false, updatable = false)
    private UUID escritorioId;

    @Column(nullable = false, length = 14)
    private String cnpj;

    @Column(name = "razao_social", nullable = false)
    private String razaoSocial;

    @Column(nullable = false, length = 2)
    private String uf;

    @Column(name = "municipio_ibge", nullable = false)
    private int municipioIbge;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Regime regime;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    /** Chave do objeto no bucket (R2/MinIO). A imagem em si nunca passa pelo banco. */
    @Column(name = "logo_chave")
    private String logoChave;

    /** Wrapper (não primitivo): versão nula diz ao Spring Data que a entidade é nova, sem SELECT antes do INSERT. */
    @Version
    private Long versao;

    protected Empresa() {
    }

    Empresa(UUID escritorioId, Cnpj cnpj, String razaoSocial, String uf, int municipioIbge, Regime regime) {
        if (municipioIbge < 1_000_000 || municipioIbge > 9_999_999) {
            throw new IllegalArgumentException("Código IBGE do município deve ter 7 dígitos");
        }
        this.id = UUID.randomUUID();
        this.escritorioId = escritorioId;
        this.cnpj = cnpj.valor();
        this.razaoSocial = razaoSocial;
        this.uf = uf.toUpperCase();
        this.municipioIbge = municipioIbge;
        this.regime = regime;
        this.criadoEm = Instant.now();
    }

    DadosEmpresa dados() {
        return new DadosEmpresa(id, escritorioId, cnpj, razaoSocial, uf, municipioIbge, regime, logoChave != null);
    }

    UUID id() {
        return id;
    }

    UUID escritorioId() {
        return escritorioId;
    }

    Optional<String> logoChave() {
        return Optional.ofNullable(logoChave);
    }

    /** @return a chave anterior, para o objeto antigo ser apagado do bucket */
    String trocarLogo(String novaChave) {
        String anterior = logoChave;
        logoChave = novaChave;
        return anterior;
    }

    String removerLogo() {
        return trocarLogo(null);
    }
}
