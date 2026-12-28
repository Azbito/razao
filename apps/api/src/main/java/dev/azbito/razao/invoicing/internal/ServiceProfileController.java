package dev.azbito.razao.invoicing.internal;

import dev.azbito.razao.platform.access.Area;
import dev.azbito.razao.platform.access.RequiresArea;
import dev.azbito.razao.platform.access.RequiresMember;
import java.net.URI;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;
import dev.azbito.razao.platform.tenancy.TenantContext;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Serviços do escritório e a lista nacional de onde eles saem. */
@Tag(name = "NFS-e")
@RestController
@RequiresArea(Area.INVOICING)
class ServiceProfileController {

    private static final int SEARCH_LIMIT = 30;

    private final ServiceProfileRepository profiles;
    private final ServiceCatalog catalog;

    ServiceProfileController(ServiceProfileRepository profiles, ServiceCatalog catalog) {
        this.profiles = profiles;
        this.catalog = catalog;
    }

    @Operation(summary = "Procurar na lista nacional de serviços")
    @RequiresMember
    @GetMapping("/api/service-catalog")
    List<ServiceCatalog.ServiceView> search(@RequestParam(defaultValue = "") @Size(max = 100) String search) {
        return catalog.search(search, SEARCH_LIMIT);
    }

    /** NBS, atividade do Simples, indicador da operação e classificação que combinam com o serviço. */
    @Operation(summary = "Um serviço da lista nacional")
    @RequiresMember
    @GetMapping("/api/service-catalog/{code}")
    ServiceCatalog.ServiceDetail detail(@PathVariable String code) {
        return catalog.detail(code).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.NFS_004, code));
    }

    @Operation(summary = "Criar serviço")
    @ApiResponse(responseCode = "201", description = "Criado", useReturnTypeSchema = true)
    @PostMapping("/api/service-profiles")
    @Transactional
    ResponseEntity<ServiceProfile.ProfileView> create(@Valid @RequestBody ServiceProfileData data) {
        requireFreeName(data, null);
        catalog.require(data);
        var profile = profiles.save(ServiceProfile.create(TenantContext.require(), data)).view(catalog);
        return ResponseEntity.created(URI.create("/api/service-profiles/" + profile.id())).body(profile);
    }

    @Operation(summary = "Serviços do escritório")
    @GetMapping("/api/service-profiles")
    @Transactional(readOnly = true)
    List<ServiceProfile.ProfileView> list() {
        return profiles.findAllByOrderByNameAsc().stream().map(p -> p.view(catalog)).toList();
    }

    @Operation(summary = "Um serviço")
    @GetMapping("/api/service-profiles/{id}")
    @Transactional(readOnly = true)
    ServiceProfile.ProfileView find(@PathVariable UUID id) {
        return require(id).view(catalog);
    }

    /** As notas já emitidas não mudam. */
    @Operation(summary = "Mudar serviço")
    @PutMapping("/api/service-profiles/{id}")
    @Transactional
    ServiceProfile.ProfileView update(@PathVariable UUID id, @Valid @RequestBody ServiceProfileData data) {
        var profile = require(id);
        requireFreeName(data, id);
        catalog.require(data);
        profile.update(data);
        return profile.view(catalog);
    }

    @Operation(summary = "Remover serviço")
    @DeleteMapping("/api/service-profiles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void remove(@PathVariable UUID id) {
        profiles.delete(require(id));
    }

    private ServiceProfile require(UUID id) {
        return profiles.findById(id).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.NFS_004, id));
    }

    private void requireFreeName(ServiceProfileData data, UUID current) {
        profiles.findByNameIgnoreCase(data.name().strip()).filter(p -> !p.id().equals(current)).ifPresent(p -> {
            throw new BusinessRuleException(ErrorCode.NFS_017, p.name()).at("name");
        });
    }
}
