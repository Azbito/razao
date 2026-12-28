package dev.azbito.razao.invoicing.internal;

import java.util.UUID;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class InvoiceSettingsService {

    private final InvoiceSettingsRepository settings;
    private final InvoiceProfileService profiles;
    private final InvoiceRepository invoices;
    private final CompanyDirectory companies;

    InvoiceSettingsService(InvoiceSettingsRepository settings, InvoiceProfileService profiles,
                               InvoiceRepository invoices, CompanyDirectory companies) {
        this.settings = settings;
        this.profiles = profiles;
        this.invoices = invoices;
        this.companies = companies;
    }

    @Transactional
    InvoiceSettingsData save(UUID companyId, InvoiceSettingsData data) {
        CompanyInfo company = companies.require(companyId);
        if (data.defaultProfileId() != null) {
            profiles.require(data.defaultProfileId());
        }
        var config = settings.findForUpdateByCompanyId(companyId)
            .orElseGet(() -> InvoiceSettings.blank(companyId, company.tenantId()));
        int last = invoices.lastNumber(companyId, data.environment(), data.series()).orElse(0);
        if (data.nextNumber() != null && data.nextNumber() <= last) {
            throw new BusinessRuleException(ErrorCode.EMI_009, data.nextNumber(), data.series(), last).at("nextNumber");
        }
        config.update(data, last + 1);
        return settings.save(config).view();
    }

    @Transactional(readOnly = true)
    InvoiceSettingsData find(UUID companyId) {
        companies.require(companyId);
        return settings.findById(companyId)
            .map(InvoiceSettings::view)
            .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMI_010, companyId));
    }
}
