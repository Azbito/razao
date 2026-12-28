package dev.azbito.razao.invoicing.internal;

import java.util.UUID;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway.Caller;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway.SefazUnavailableException;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** Testa a ligação com a SEFAZ antes da primeira nota: certificado, credenciamento e servidor. */
@Component
class SefazStatus {

    private final CompanyDirectory companies;
    private final InvoiceSettingsRepository settings;
    private final CertificateService certificates;
    private final SefazGateway sefaz;

    SefazStatus(CompanyDirectory companies, InvoiceSettingsRepository settings, CertificateService certificates, SefazGateway sefaz) {
        this.companies = companies;
        this.settings = settings;
        this.certificates = certificates;
        this.sefaz = sefaz;
    }

    /** @param simulated a SEFAZ é a simulada: a resposta não diz nada sobre a de verdade */
    record View(boolean available, boolean simulated, String state, Environment environment, @Nullable String code, @Nullable String reason) {
    }

    View of(UUID companyId) {
        var company = companies.require(companyId);
        Environment environment = settings.findById(companyId).map(InvoiceSettings::environment)
            .orElseThrow(() -> new BusinessRuleException(ErrorCode.EMI_002, companyId));
        try {
            var reply = sefaz.serviceStatus(new Caller(company.state(), environment, certificates.require(company)));
            return new View(reply.outcome() == SefazGateway.Outcome.ACCEPTED, sefaz.simulated(), company.state(), environment,
                reply.code(), reply.reason());
        } catch (SefazUnavailableException e) {
            return new View(false, sefaz.simulated(), company.state(), environment, null, e.getMessage());
        }
    }
}
