package dev.azbito.razao.taxperiod.internal;

import dev.azbito.razao.platform.access.Area;
import dev.azbito.razao.platform.access.RequiresArea;
import java.time.YearMonth;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** {@code period} no formato {@code AAAA-MM}. Vale para a raiz do CNPJ: matriz e filiais têm a mesma apuração. */
@Tag(name = "Apuração", description = "CBS e IBS do mês, por raiz do CNPJ")
@RestController
@RequiresArea(Area.TAXES)
@RequestMapping("/api/companies/{companyId}/tax-periods/{period}")
class TaxPeriodController {

    private final TaxPeriodService service;

    TaxPeriodController(TaxPeriodService service) {
        this.service = service;
    }

    record Reopening(@NotBlank @Size(min = 5, max = 255) String reason) {
    }

    @Operation(summary = "Apuração do mês")
    @GetMapping
    TaxPeriodView find(@PathVariable UUID companyId, @PathVariable YearMonth period) {
        return service.find(companyId, period);
    }

    @Operation(summary = "Fechar o mês")
    @PostMapping("/close")
    TaxPeriodView close(@PathVariable UUID companyId, @PathVariable YearMonth period) {
        return service.close(companyId, period);
    }

    @Operation(summary = "Reabrir o último mês fechado")
    @PostMapping("/reopen")
    TaxPeriodView reopen(@PathVariable UUID companyId, @PathVariable YearMonth period, @Valid @RequestBody Reopening request) {
        return service.reopen(companyId, period, request.reason().strip());
    }
}
