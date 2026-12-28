package dev.azbito.razao.invoicing.internal;

import java.time.Instant;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.invoicing.internal.nfe.DigitalCertificate;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Certificado A1 de uma raiz de CNPJ. O arquivo e a senha estão cifrados pelo {@code SecretBox}. */
@Entity
@Table(name = "company_certificate")
class CompanyCertificate {

    @Id
    private UUID id;
    @Column(name = "tenant_id", updatable = false)
    private UUID tenantId;
    @Column(name = "company_id")
    private UUID companyId;
    @Column(name = "tax_id_root", updatable = false)
    private String taxIdRoot;
    @Column(name = "tax_id")
    private String taxId;
    private String subject;
    private String issuer;
    @Column(name = "valid_from")
    private Instant validFrom;
    @Column(name = "valid_to")
    private Instant validTo;
    private byte[] certificate;
    @Column(name = "certificate_password")
    private byte[] certificatePassword;
    @Column(name = "uploaded_at")
    private Instant uploadedAt;
    @Column(name = "uploaded_by")
    private String uploadedBy;
    @Version
    private Long version;

    protected CompanyCertificate() {
    }

    static CompanyCertificate of(CompanyInfo company) {
        var c = new CompanyCertificate();
        c.id = UUID.randomUUID();
        c.tenantId = company.tenantId();
        c.taxIdRoot = company.taxIdRoot();
        return c;
    }

    void replace(UUID companyId, String taxId, DigitalCertificate certificate, byte[] sealedFile, byte[] sealedPassword,
                 Instant at, String by) {
        this.companyId = companyId;
        this.taxId = taxId;
        this.subject = cut(certificate.subject());
        this.issuer = cut(certificate.issuer());
        this.validFrom = certificate.validFrom();
        this.validTo = certificate.validTo();
        this.certificate = sealedFile;
        this.certificatePassword = sealedPassword;
        this.uploadedAt = at;
        this.uploadedBy = by;
    }

    private static String cut(String name) {
        return name.length() <= 300 ? name : name.substring(0, 300);
    }

    UUID id() {
        return id;
    }

    byte[] certificate() {
        return certificate;
    }

    byte[] certificatePassword() {
        return certificatePassword;
    }

    View view(Instant now) {
        return new View(taxId, subject, issuer, validFrom, validTo, now.isAfter(validTo), uploadedAt, uploadedBy);
    }

    /** Nunca inclui o arquivo nem a senha. */
    record View(String taxId, String subject, String issuer, Instant validFrom, Instant validTo, boolean expired,
                Instant uploadedAt, String uploadedBy) {
    }
}
