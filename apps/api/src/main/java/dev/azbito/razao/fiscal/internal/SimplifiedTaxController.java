package dev.azbito.razao.fiscal.internal;

import dev.azbito.razao.platform.access.Area;
import dev.azbito.razao.platform.access.RequiresArea;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Alíquotas efetivas do Simples Nacional, por mês e atividade. Valem para todos os estabelecimentos da raiz. */
@Tag(name = "Simples Nacional", description = "Alíquotas efetivas do mês, como saem da guia única")
@RestController
@RequiresArea(Area.TAXES)
@RequestMapping("/api/companies/{companyId}/simplified-rates")
class SimplifiedTaxController {

    private final SimplifiedTax simplified;

    SimplifiedTaxController(SimplifiedTax simplified) {
        this.simplified = simplified;
    }

    @Operation(summary = "Alíquotas do ano")
    @GetMapping
    List<SimplifiedTax.Month> list(@PathVariable UUID companyId, @RequestParam @Min(2020) @Max(2099) int year) {
        return simplified.list(companyId, year);
    }

    /** Substitui as alíquotas do mês. */
    @Operation(summary = "Informar alíquotas do mês")
    @PutMapping("/{period}")
    SimplifiedTax.Month save(@PathVariable UUID companyId, @PathVariable YearMonth period,
                             @Valid @RequestBody SimplifiedTax.MonthRates rates) {
        return simplified.save(companyId, period, rates);
    }
}
