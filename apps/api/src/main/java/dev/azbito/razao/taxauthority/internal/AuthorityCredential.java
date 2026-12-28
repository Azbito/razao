package dev.azbito.razao.taxauthority.internal;

import java.time.Instant;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyInfo;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Credencial da API da Receita, uma por raiz de CNPJ. O segredo está cifrado pelo {@code SecretBox}. */
@Entity
@Table(name = "authority_credential")
class AuthorityCredential {

    @Id
    private UUID id;
    @Column(name = "tenant_id", updatable = false)
    private UUID tenantId;
    @Column(name = "company_id")
    private UUID companyId;
    @Column(name = "tax_id_root", updatable = false)
    private String taxIdRoot;
    @Column(name = "client_id")
    private String clientId;
    @Column(name = "client_secret")
    private byte[] clientSecret;
    @Column(name = "saved_at")
    private Instant savedAt;
    @Column(name = "saved_by")
    private String savedBy;
    @Version
    private Long version;

    protected AuthorityCredential() {
    }

    static AuthorityCredential of(CompanyInfo company) {
        var c = new AuthorityCredential();
        c.id = UUID.randomUUID();
        c.tenantId = company.tenantId();
        c.taxIdRoot = company.taxIdRoot();
        return c;
    }

    void replace(UUID companyId, String clientId, byte[] sealedSecret, Instant at, String by) {
        this.companyId = companyId;
        this.clientId = clientId;
        this.clientSecret = sealedSecret;
        this.savedAt = at;
        this.savedBy = by;
    }

    UUID id() {
        return id;
    }

    UUID tenantId() {
        return tenantId;
    }

    UUID companyId() {
        return companyId;
    }

    String taxIdRoot() {
        return taxIdRoot;
    }

    String clientId() {
        return clientId;
    }

    byte[] clientSecret() {
        return clientSecret;
    }

    /** O que a tela manda. */
    record NewCredential(@NotBlank @Size(max = 200) String clientId, @NotBlank @Size(max = 500) String clientSecret) {

        /** O segredo não pode parar num log. */
        @Override
        public String toString() {
            return "NewCredential[clientId=" + clientId + "]";
        }
    }

    /**
     * Nunca inclui o segredo.
     *
     * @param simulated a API está sem conversa com a Receita: o extrato é montado com as notas daqui
     */
    record View(String clientId, Instant savedAt, String savedBy, boolean simulated) {
    }

    View view(boolean simulated) {
        return new View(clientId, savedAt, savedBy, simulated);
    }
}
