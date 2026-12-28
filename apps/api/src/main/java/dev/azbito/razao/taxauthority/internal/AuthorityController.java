package dev.azbito.razao.taxauthority.internal;

import dev.azbito.razao.platform.access.Area;
import dev.azbito.razao.platform.access.RequiresArea;
import dev.azbito.razao.platform.access.RequiresMember;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Vale para todos os estabelecimentos da mesma raiz do CNPJ. */
@Tag(name = "Receita Federal", description = "Apuração assistida da CBS: extrato, conferência e DARF")
@RestController
@RequiresArea(Area.TAXES)
@RequestMapping("/api/companies/{companyId}")
class AuthorityController {

    private final AuthorityService service;

    AuthorityController(AuthorityService service) {
        this.service = service;
    }

    /**
     * @param period só em {@code PAYMENT_SLIP}: mês da apuração
     * @param amount só em {@code PAYMENT_SLIP}: valor de um pagamento parcial; sem ele, o DARF sai com tudo
     */
    record NewRequest(@NotNull AuthorityRequest.Kind kind, YearMonth period,
                      @DecimalMin("0.01") @Digits(integer = 13, fraction = 2) BigDecimal amount) {
    }

    @Operation(summary = "Credencial da empresa na Receita")
    @RequiresMember
    @GetMapping("/authority-credential")
    AuthorityCredential.View credential(@PathVariable UUID companyId) {
        return service.credential(companyId);
    }

    /** Testa a credencial na hora e só guarda a que funciona. O segredo fica cifrado e não volta em nenhuma resposta. */
    @Operation(summary = "Guardar credencial da Receita")
    @RequiresArea(Area.CREDENTIALS)
    @PutMapping("/authority-credential")
    AuthorityCredential.View save(@PathVariable UUID companyId, @Valid @RequestBody AuthorityCredential.NewCredential request) {
        return service.save(companyId, request);
    }

    @Operation(summary = "Remover credencial da Receita")
    @RequiresArea(Area.CREDENTIALS)
    @DeleteMapping("/authority-credential")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable UUID companyId) {
        service.remove(companyId);
    }

    @Operation(summary = "Últimos pedidos à Receita")
    @GetMapping("/authority-requests")
    List<AuthorityRequest.View> recent(@PathVariable UUID companyId) {
        return service.recent(companyId);
    }

    /** A resposta vem depois: acompanhe em {@code GET /authority-requests}. */
    @Operation(summary = "Pedir extrato ou DARF à Receita")
    @PostMapping("/authority-requests")
    @ResponseStatus(HttpStatus.ACCEPTED)
    AuthorityRequest.View request(@PathVariable UUID companyId, @Valid @RequestBody NewRequest request) {
        boolean slip = request.kind() == AuthorityRequest.Kind.PAYMENT_SLIP;
        return service.request(companyId, request.kind(), slip ? request.period() : null, slip ? request.amount() : null);
    }
}
