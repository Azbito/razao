package dev.azbito.razao.apuracao.internal;

import java.time.YearMonth;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/companies/{companyId}/tax-periods/{period}")
class ApuracaoController {

    private final ApuracaoService servico;

    ApuracaoController(ApuracaoService servico) {
        this.servico = servico;
    }

    /** @param competencia path {@code period}, no formato {@code AAAA-MM} */
    @GetMapping
    ApuracaoView consultar(@PathVariable("companyId") UUID empresaId, @PathVariable("period") YearMonth competencia) {
        return servico.consultar(empresaId, competencia);
    }

    @PostMapping("/close")
    ApuracaoView fechar(@PathVariable("companyId") UUID empresaId, @PathVariable("period") YearMonth competencia) {
        return servico.fechar(empresaId, competencia);
    }
}
