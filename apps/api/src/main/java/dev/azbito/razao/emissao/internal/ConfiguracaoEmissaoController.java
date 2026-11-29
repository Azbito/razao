package dev.azbito.razao.emissao.internal;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Dados de emissão da empresa (IE, endereço, série, numeração, perfil, ambiente). */
@RestController
@RequestMapping("/api/companies/{companyId}/invoice-settings")
class ConfiguracaoEmissaoController {

    private final ConfiguracaoEmissaoService servico;

    ConfiguracaoEmissaoController(ConfiguracaoEmissaoService servico) {
        this.servico = servico;
    }

    @GetMapping
    DadosConfiguracao buscar(@PathVariable("companyId") UUID empresaId) {
        return servico.buscar(empresaId);
    }

    /** Cria ou substitui. */
    @PutMapping
    DadosConfiguracao salvar(@PathVariable("companyId") UUID empresaId, @Valid @RequestBody DadosConfiguracao dados) {
        return servico.salvar(empresaId, dados);
    }
}
