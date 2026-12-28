package dev.azbito.razao.fiscal.internal;

import dev.azbito.razao.platform.access.Area;
import dev.azbito.razao.platform.access.RequiresArea;
import java.util.UUID;

import dev.azbito.razao.fiscal.OperationType;
import dev.azbito.razao.platform.web.PageOf;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Receita Federal", description = "Apuração assistida da CBS: extrato, conferência e DARF")
@RestController
@RequiresArea(Area.TAXES)
class StatementCheckController {

    private final StatementCheck check;

    StatementCheckController(StatementCheck check) {
        this.check = check;
    }

    /**
     * Compara, pela chave de acesso, o último extrato da Receita com as notas registradas da raiz do CNPJ.
     *
     * @param type    {@code PURCHASE} confere créditos; {@code SALE}, débitos
     * @param outcome só as notas com este resultado
     */
    @Operation(summary = "Conferir notas com o extrato da Receita")
    @GetMapping("/api/companies/{companyId}/authority-comparison")
    StatementCheck.Comparison compare(@PathVariable UUID companyId, @RequestParam OperationType type,
                                      @RequestParam(required = false) StatementCheck.Outcome outcome,
                                      @RequestParam(defaultValue = "0") @Min(0) int page,
                                      @RequestParam(defaultValue = "" + PageOf.DEFAULT_SIZE) @Min(1) @Max(200) int size) {
        return check.compare(companyId, type, outcome, page, size);
    }
}
