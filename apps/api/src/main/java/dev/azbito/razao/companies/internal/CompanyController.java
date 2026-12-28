package dev.azbito.razao.companies.internal;

import dev.azbito.razao.platform.access.Area;
import dev.azbito.razao.platform.access.RequiresArea;
import dev.azbito.razao.platform.access.RequiresMember;
import java.net.URI;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.companies.Regime;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Empresas", description = "Empresas atendidas pelo escritório")
@RestController
@RequiresArea(Area.COMPANIES)
@RequestMapping("/api/companies")
class CompanyController {

    private final CompanyService service;

    CompanyController(CompanyService service) {
        this.service = service;
    }

    /**
     * @param recoversIcms      opcional, padrão verdadeiro: o ICMS das compras vira crédito
     * @param recoversPisCofins opcional, padrão falso: PIS e COFINS das compras viram crédito (não cumulativo)
     */
    record NewCompany(
        @NotBlank String taxId,
        @NotBlank @Size(max = 200) String legalName,
        @NotBlank @Pattern(regexp = "[A-Za-z]{2}") String state,
        @NotNull @Min(1_000_000) @Max(9_999_999) Integer cityCode,
        @NotNull Regime regime,
        Boolean recoversIcms,
        Boolean recoversPisCofins) {

        CompanyData data() {
            return new CompanyData(legalName, state, cityCode, regime, recoversIcms, recoversPisCofins);
        }
    }

    record CompanyUpdate(
        @NotBlank @Size(max = 200) String legalName,
        @NotBlank @Pattern(regexp = "[A-Za-z]{2}") String state,
        @NotNull @Min(1_000_000) @Max(9_999_999) Integer cityCode,
        @NotNull Regime regime,
        Boolean recoversIcms,
        Boolean recoversPisCofins) {

        CompanyData data() {
            return new CompanyData(legalName, state, cityCode, regime, recoversIcms, recoversPisCofins);
        }
    }

    @Operation(summary = "Cadastrar empresa")
    @ApiResponse(responseCode = "201", description = "Criado", useReturnTypeSchema = true)
    @PostMapping
    ResponseEntity<CompanyInfo> create(@Valid @RequestBody NewCompany req) {
        var company = service.create(req.taxId(), req.data());
        return ResponseEntity.created(URI.create("/api/companies/" + company.id())).body(company);
    }

    /** O CNPJ não muda. Trocar o regime vale para matriz e filiais. */
    @Operation(summary = "Mudar cadastro da empresa")
    @PutMapping("/{id}")
    CompanyInfo update(@PathVariable UUID id, @Valid @RequestBody CompanyUpdate req) {
        return service.update(id, req.data());
    }

    @Operation(summary = "Empresas do escritório")
    @RequiresMember
    @GetMapping
    List<CompanyInfo> list() {
        return service.list();
    }

    @Operation(summary = "Uma empresa")
    @RequiresMember
    @GetMapping("/{id}")
    CompanyInfo find(@PathVariable UUID id) {
        return service.require(id);
    }
}
