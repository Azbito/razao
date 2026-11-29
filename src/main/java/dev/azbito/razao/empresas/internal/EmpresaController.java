package dev.azbito.razao.empresas.internal;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.empresas.DadosEmpresa;
import dev.azbito.razao.empresas.Regime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/companies")
class EmpresaController {

    private final EmpresaService servico;

    EmpresaController(EmpresaService servico) {
        this.servico = servico;
    }

    record NovaEmpresa(
        @NotBlank String cnpj,
        @NotBlank String razaoSocial,
        @NotBlank @Pattern(regexp = "[A-Za-z]{2}") String uf,
        @Min(1_000_000) @Max(9_999_999) int municipioIbge,
        @NotNull Regime regime) {
    }

    @PostMapping
    ResponseEntity<DadosEmpresa> cadastrar(@Valid @RequestBody NovaEmpresa req) {
        var empresa = servico.cadastrar(req.cnpj(), req.razaoSocial(), req.uf(), req.municipioIbge(), req.regime());
        return ResponseEntity.created(URI.create("/api/companies/" + empresa.id())).body(empresa);
    }

    @GetMapping
    List<DadosEmpresa> listar() {
        return servico.listar();
    }

    @GetMapping("/{id}")
    DadosEmpresa buscar(@PathVariable UUID id) {
        return servico.exigir(id);
    }
}
