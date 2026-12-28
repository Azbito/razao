package dev.azbito.razao.invoicing.internal;

import dev.azbito.razao.platform.access.Area;
import dev.azbito.razao.platform.access.RequiresArea;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Dados de emissão da empresa (IE, endereço, série, numeração, perfil, ambiente). */
@Tag(name = "Emissão")
@RestController
@RequiresArea(Area.INVOICING)
@RequestMapping("/api/companies/{companyId}/invoice-settings")
class InvoiceSettingsController {

    private final InvoiceSettingsService service;

    InvoiceSettingsController(InvoiceSettingsService service) {
        this.service = service;
    }

    @Operation(summary = "Dados de emissão da empresa")
    @GetMapping
    InvoiceSettingsData find(@PathVariable("companyId") UUID companyId) {
        return service.find(companyId);
    }

    /** Cria ou substitui. */
    @Operation(summary = "Mudar dados de emissão")
    @PutMapping
    InvoiceSettingsData save(@PathVariable("companyId") UUID companyId, @Valid @RequestBody InvoiceSettingsData data) {
        return service.save(companyId, data);
    }
}
