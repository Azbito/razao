package dev.azbito.razao.empresas;

import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.RecursoNaoEncontradoException;

/** Porta de leitura que os outros módulos usam. Respeita o escritório atual (RLS). */
public interface EmpresaConsulta {

    Optional<DadosEmpresa> buscar(UUID empresaId);

    default DadosEmpresa exigir(UUID empresaId) {
        return buscar(empresaId).orElseThrow(() -> new RecursoNaoEncontradoException(CodigoErro.EMP_001, empresaId));
    }
}
