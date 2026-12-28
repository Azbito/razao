package dev.azbito.razao.invoicing.internal;

import dev.azbito.razao.platform.access.Area;
import dev.azbito.razao.platform.access.RequiresArea;
import java.net.URI;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Perfis de emissão do escritório: configurados uma vez, usados por várias empresas. */
@Tag(name = "Perfis de emissão", description = "Regras de tributação reutilizadas nas notas")
@RestController
@RequiresArea(Area.INVOICING)
@RequestMapping("/api/invoice-profiles")
class InvoiceProfileController {

    private final InvoiceProfileService service;

    InvoiceProfileController(InvoiceProfileService service) {
        this.service = service;
    }

    @Operation(summary = "Criar perfil")
    @ApiResponse(responseCode = "201", description = "Criado", useReturnTypeSchema = true)
    @PostMapping
    ResponseEntity<InvoiceProfile.ProfileView> create(@Valid @RequestBody InvoiceProfileData data) {
        var profile = service.create(data);
        return ResponseEntity.created(URI.create("/api/invoice-profiles/" + profile.id())).body(profile);
    }

    @Operation(summary = "Perfis do escritório")
    @GetMapping
    List<InvoiceProfile.ProfileView> list() {
        return service.list();
    }

    @Operation(summary = "Um perfil")
    @GetMapping("/{id}")
    InvoiceProfile.ProfileView find(@PathVariable UUID id) {
        return service.find(id);
    }

    @Operation(summary = "Mudar perfil")
    @PutMapping("/{id}")
    InvoiceProfile.ProfileView update(@PathVariable UUID id, @Valid @RequestBody InvoiceProfileData data) {
        return service.update(id, data);
    }

    @Operation(summary = "Remover perfil")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable UUID id) {
        service.remove(id);
    }
}
