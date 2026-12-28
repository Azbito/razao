package dev.azbito.razao.platform.access;

import java.util.Map;

import dev.azbito.razao.platform.tenancy.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Equipe", description = "Funções e permissões de quem trabalha no escritório")
@RestController
class MeController {

    private final AccessStore store;

    MeController(AccessStore store) {
        this.store = store;
    }

    /**
     * @param role    nome da função; ausente para quem espera liberação
     * @param pending sem nada liberado ainda
     */
    record Me(String name, @Nullable String role, boolean administrator, boolean allCompanies, boolean pending,
              Map<Area, Level> permissions) {
    }

    /** A primeira chamada de alguém novo já o coloca na lista do administrador. */
    @Operation(summary = "Quem sou e o que posso fazer")
    @OpenToAuthenticated
    @GetMapping("/api/me")
    public Me me() {
        var access = store.current();
        return new Me(TenantContext.actor().name(), access.role(), access.administrator(), access.allCompanies(),
            !access.member(), access.permissions());
    }
}
