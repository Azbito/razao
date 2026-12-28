package dev.azbito.razao.companies.internal;

import dev.azbito.razao.platform.access.Area;
import dev.azbito.razao.platform.access.RequiresArea;
import dev.azbito.razao.platform.access.RequiresMember;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Empresas")
@RestController
@RequiresArea(Area.COMPANIES)
@RequestMapping("/api/companies/{companyId}/logo")
class LogoController {

    private final CompanyLogoService service;

    LogoController(CompanyLogoService service) {
        this.service = service;
    }

    /** multipart/form-data com o campo {@code file}. Substitui o logo anterior. */
    @Operation(summary = "Trocar logo")
    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    CompanyLogoService.LogoView send(@PathVariable("companyId") UUID companyId, @RequestPart("file") MultipartFile file) {
        return service.send(companyId, file);
    }

    /** URL para exibir o logo (assinada e temporária, ou pública se o bucket tiver domínio). */
    @Operation(summary = "Endereço do logo")
    @RequiresMember
    @GetMapping
    CompanyLogoService.LogoView find(@PathVariable("companyId") UUID companyId) {
        return service.find(companyId);
    }

    @Operation(summary = "Remover logo")
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable("companyId") UUID companyId) {
        service.remove(companyId);
    }
}
