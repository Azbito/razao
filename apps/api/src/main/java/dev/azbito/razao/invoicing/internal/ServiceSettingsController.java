package dev.azbito.razao.invoicing.internal;

import dev.azbito.razao.platform.access.Area;
import dev.azbito.razao.platform.access.RequiresArea;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Dados da empresa para emitir NFS-e: ambiente, série e numeração. */
@Tag(name = "NFS-e", description = "Nota de serviço pelo padrão nacional")
@RestController
@RequiresArea(Area.INVOICING)
@RequestMapping("/api/companies/{companyId}/service-settings")
class ServiceSettingsController {

    private final ServiceSettingsRepository settings;
    private final ServiceInvoiceRepository invoices;
    private final CompanyDirectory companies;

    ServiceSettingsController(ServiceSettingsRepository settings, ServiceInvoiceRepository invoices, CompanyDirectory companies) {
        this.settings = settings;
        this.invoices = invoices;
        this.companies = companies;
    }

    @Operation(summary = "Dados de NFS-e da empresa")
    @GetMapping
    @Transactional(readOnly = true)
    ServiceSettingsData find(@PathVariable UUID companyId) {
        CompanyInfo company = companies.require(companyId);
        return settings.findById(companyId).map(ServiceSettings::view)
            .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.NFS_003, company.legalName()));
    }

    /** Cria ou substitui. */
    @Operation(summary = "Mudar dados de NFS-e")
    @PutMapping
    @Transactional
    ServiceSettingsData save(@PathVariable UUID companyId, @Valid @RequestBody ServiceSettingsData data) {
        CompanyInfo company = companies.require(companyId);
        var config = settings.findForUpdateByCompanyId(companyId)
            .orElseGet(() -> ServiceSettings.blank(companyId, company.tenantId()));
        long last = invoices.lastNumber(companyId, data.environment(), data.series()).orElse(0L);
        if (data.nextNumber() != null && data.nextNumber() <= last) {
            throw new BusinessRuleException(ErrorCode.NFS_014, data.nextNumber(), data.series(), last).at("nextNumber");
        }
        config.update(data, last + 1);
        return settings.save(config).view();
    }
}
