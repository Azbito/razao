package dev.azbito.razao.emissao.internal;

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

/** Perfis de emissão do escritório: configurados uma vez, usados por várias empresas. */
@RestController
@RequestMapping("/api/invoice-profiles")
class PerfilEmissaoController {

    private final PerfilEmissaoService servico;

    PerfilEmissaoController(PerfilEmissaoService servico) {
        this.servico = servico;
    }

    @PostMapping
    ResponseEntity<PerfilEmissao.PerfilView> criar(@Valid @RequestBody DadosPerfil dados) {
        var perfil = servico.criar(dados);
        return ResponseEntity.created(URI.create("/api/invoice-profiles/" + perfil.id())).body(perfil);
    }

    @GetMapping
    List<PerfilEmissao.PerfilView> listar() {
        return servico.listar();
    }

    @GetMapping("/{id}")
    PerfilEmissao.PerfilView buscar(@PathVariable UUID id) {
        return servico.buscar(id);
    }

    @PutMapping("/{id}")
    PerfilEmissao.PerfilView atualizar(@PathVariable UUID id, @Valid @RequestBody DadosPerfil dados) {
        return servico.atualizar(id, dados);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remover(@PathVariable UUID id) {
        servico.remover(id);
    }
}
