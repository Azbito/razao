package dev.azbito.razao.platform.access;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;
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

@Tag(name = "Equipe")
@RestController
@RequestMapping("/api/team")
@RequiresAdministrator
class TeamController {

    private final TeamService team;

    TeamController(TeamService team) {
        this.team = team;
    }

    /** @param permissions área ausente é sem acesso; ignorado em função de administrador */
    record RoleRequest(@NotBlank @Size(max = 60) String name, boolean administrator, @NotNull Map<Area, Level> permissions) {

        TeamService.RoleData data() {
            return new TeamService.RoleData(name, administrator, administrator ? Map.of() : permissions);
        }
    }

    /**
     * @param roleId     sem função a pessoa não vê nada
     * @param taxIdRoots raízes de CNPJ (8 caracteres) liberadas; ignorado com {@code allCompanies}
     */
    record MemberRequest(@Nullable UUID roleId, boolean allCompanies, @NotNull Set<@NotBlank String> taxIdRoots) {
    }

    record RoleCreated(UUID id) {
    }

    @Operation(summary = "Funções do escritório")
    @GetMapping("/roles")
    List<TeamService.Role> roles() {
        return team.roles();
    }

    @Operation(summary = "Criar função")
    @ApiResponse(responseCode = "201", description = "Criado", useReturnTypeSchema = true)
    @PostMapping("/roles")
    ResponseEntity<RoleCreated> create(@Valid @RequestBody RoleRequest request) {
        var id = team.create(request.data());
        return ResponseEntity.created(URI.create("/api/team/roles/" + id)).body(new RoleCreated(id));
    }

    @Operation(summary = "Mudar função")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PutMapping("/roles/{id}")
    void update(@PathVariable UUID id, @Valid @RequestBody RoleRequest request) {
        team.update(id, request.data());
    }

    @Operation(summary = "Apagar função sem ninguém nela")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/roles/{id}")
    void delete(@PathVariable UUID id) {
        team.delete(id);
    }

    /** Quem ainda espera liberação vem primeiro. A pessoa aparece aqui depois de entrar uma vez. */
    @Operation(summary = "Pessoas do escritório")
    @GetMapping("/members")
    List<TeamService.Member> members() {
        return team.members();
    }

    @Operation(summary = "Definir função e empresas de uma pessoa")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PutMapping("/members/{id}")
    void change(@PathVariable UUID id, @Valid @RequestBody MemberRequest request) {
        team.change(id, new TeamService.MemberAccess(request.roleId(), request.allCompanies(), request.taxIdRoots()));
    }
}
