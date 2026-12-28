package dev.azbito.razao.companies.internal;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.companies.CompanyTaxId;
import dev.azbito.razao.companies.Regime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "company")
class Company {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 14)
    private String taxId;

    @Column(name = "legal_name", nullable = false)
    private String legalName;

    @Column(nullable = false, length = 2)
    private String state;

    @Column(name = "city_code", nullable = false)
    private int cityCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Regime regime;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "recovers_icms", nullable = false)
    private boolean recoversIcms;

    @Column(name = "recovers_pis_cofins", nullable = false)
    private boolean recoversPisCofins;

    /** Chave do objeto no bucket (R2/MinIO). A imagem em si nunca passa pelo banco. */
    @Column(name = "logo_key")
    private String logoKey;

    /** Wrapper (não primitivo): versão nula diz ao Spring Data que a entidade é nova, sem SELECT antes do INSERT. */
    @Version
    private Long version;

    protected Company() {
    }

    Company(UUID tenantId, CompanyTaxId taxId, CompanyData data) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.taxId = taxId.value();
        this.createdAt = Instant.now();
        update(data);
    }

    /** O CNPJ não muda: outro CNPJ é outra empresa. */
    void update(CompanyData data) {
        legalName = data.legalName();
        state = data.state();
        cityCode = data.cityCode();
        regime = data.regime();
        recoversIcms = data.recoversIcms();
        recoversPisCofins = data.recoversPisCofins();
    }

    void changeRegime(Regime newRegime) {
        regime = newRegime;
    }

    Regime regime() {
        return regime;
    }

    CompanyInfo data() {
        return new CompanyInfo(id, tenantId, taxId, legalName, state, cityCode, regime, logoKey != null,
            recoversIcms, recoversPisCofins);
    }

    UUID id() {
        return id;
    }

    UUID tenantId() {
        return tenantId;
    }

    Optional<String> logoKey() {
        return Optional.ofNullable(logoKey);
    }

    /** @return a chave anterior, para o objeto antigo ser apagado do bucket */
    String replaceLogo(String newKey) {
        String previous = logoKey;
        logoKey = newKey;
        return previous;
    }

    String removeLogo() {
        return replaceLogo(null);
    }
}
