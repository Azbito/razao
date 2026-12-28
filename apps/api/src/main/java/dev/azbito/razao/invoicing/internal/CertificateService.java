package dev.azbito.razao.invoicing.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.invoicing.internal.nfe.DigitalCertificate;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;
import dev.azbito.razao.platform.secrets.SecretBox;
import dev.azbito.razao.platform.tenancy.TenantContext;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Certificado digital das empresas. Um A1 vale para todos os estabelecimentos da mesma raiz do CNPJ.
 * O arquivo e a senha entram cifrados e nunca voltam pela API.
 */
@Service
class CertificateService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.of("America/Sao_Paulo"));

    private final CompanyCertificateRepository certificates;
    private final CompanyDirectory companies;
    private final SecretBox secrets;
    private final SefazGateway sefaz;
    private final DigitalCertificate development;
    private final Clock clock;

    CertificateService(CompanyCertificateRepository certificates, CompanyDirectory companies, SecretBox secrets,
                       SefazGateway sefaz, DigitalCertificate development, Clock clock) {
        this.certificates = certificates;
        this.companies = companies;
        this.secrets = secrets;
        this.sefaz = sefaz;
        this.development = development;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CompanyCertificate.View find(UUID companyId) {
        return stored(companies.require(companyId)).view(clock.instant());
    }

    /** Guarda o certificado, ou troca o que a empresa já tinha. */
    @Transactional
    public CompanyCertificate.View save(UUID companyId, byte[] file, String password) {
        var company = companies.require(companyId);
        DigitalCertificate certificate;
        try {
            certificate = DigitalCertificate.load(file, password.toCharArray());
        } catch (DigitalCertificate.InvalidCertificateException e) {
            throw new BusinessRuleException(ErrorCode.EMI_015).at("password");
        }
        String taxId = certificate.taxId().filter(id -> id.startsWith(company.taxIdRoot()))
            .orElseThrow(() -> new BusinessRuleException(ErrorCode.EMI_016,
                certificate.taxId().orElseGet(certificate::subject), company.taxId()).at("file"));
        requireValid(certificate, "file");
        var stored = certificates.findByTaxIdRoot(company.taxIdRoot()).orElseGet(() -> CompanyCertificate.of(company));
        stored.replace(companyId, taxId, certificate, secrets.seal(file, context(company, "file")),
            secrets.seal(password, context(company, "password")), Instant.now(), TenantContext.actor().name());
        return certificates.save(stored).view(clock.instant());
    }

    @Transactional
    public void remove(UUID companyId) {
        certificates.delete(stored(companies.require(companyId)));
    }

    /** O certificado que assina a NF-e e se apresenta à SEFAZ. */
    @Transactional(readOnly = true)
    public DigitalCertificate require(CompanyInfo company) {
        return require(company, sefaz.simulated());
    }

    /**
     * @param simulated quem recebe a nota é um simulador: a empresa sem certificado usa o de desenvolvimento,
     *                  para dar para experimentar o sistema
     */
    @Transactional(readOnly = true)
    public DigitalCertificate require(CompanyInfo company, boolean simulated) {
        var stored = certificates.findByTaxIdRoot(company.taxIdRoot());
        if (stored.isEmpty()) {
            if (simulated) {
                return development;
            }
            throw new BusinessRuleException(ErrorCode.EMI_014, company.legalName());
        }
        var certificate = DigitalCertificate.load(secrets.open(stored.get().certificate(), context(company, "file")),
            secrets.openText(stored.get().certificatePassword(), context(company, "password")).toCharArray());
        requireValid(certificate, null);
        return certificate;
    }

    private void requireValid(DigitalCertificate certificate, String field) {
        Instant now = clock.instant();
        if (now.isAfter(certificate.validTo()) || now.isBefore(certificate.validFrom())) {
            var e = new BusinessRuleException(ErrorCode.EMI_017, DAY.format(certificate.validFrom()), DAY.format(certificate.validTo()));
            throw field == null ? e : e.at(field);
        }
    }

    private CompanyCertificate stored(CompanyInfo company) {
        return certificates.findByTaxIdRoot(company.taxIdRoot())
            .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMI_022, company.legalName()));
    }

    private static String context(CompanyInfo company, String part) {
        return "certificate:%s:%s:%s".formatted(company.tenantId(), company.taxIdRoot(), part);
    }
}
