package dev.azbito.razao.emissao.internal;

import java.util.List;
import java.util.UUID;

import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.RecursoNaoEncontradoException;
import dev.azbito.razao.plataforma.erros.RegraDeNegocioException;
import dev.azbito.razao.plataforma.tenancy.TenantContext;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PerfilEmissaoService {

    private final PerfilEmissaoRepository perfis;
    private final ConfiguracaoEmissaoRepository configuracoes;

    PerfilEmissaoService(PerfilEmissaoRepository perfis, ConfiguracaoEmissaoRepository configuracoes) {
        this.perfis = perfis;
        this.configuracoes = configuracoes;
    }

    @Transactional
    PerfilEmissao.PerfilView criar(DadosPerfil dados) {
        var perfil = PerfilEmissao.criar(TenantContext.exigir(), dados);
        if (perfil.padrao()) {
            perfis.desmarcarPadraoExceto(perfil.id());
        }
        return perfis.save(perfil).view();
    }

    @Transactional
    PerfilEmissao.PerfilView atualizar(UUID id, DadosPerfil dados) {
        var perfil = exigir(id);
        if (Boolean.TRUE.equals(dados.padraoDoEscritorio()) && !perfil.padrao()) {
            perfis.desmarcarPadraoExceto(id);
            perfil = exigir(id); // o clear do update em massa desanexa a entidade
        }
        perfil.atualizar(dados);
        return perfis.saveAndFlush(perfil).view();
    }

    @Transactional(readOnly = true)
    List<PerfilEmissao.PerfilView> listar() {
        return perfis.findAllByOrderByNomeAsc().stream().map(PerfilEmissao::view).toList();
    }

    @Transactional(readOnly = true)
    PerfilEmissao.PerfilView buscar(UUID id) {
        return exigir(id).view();
    }

    @Transactional
    void remover(UUID id) {
        var perfil = exigir(id);
        long empresas = configuracoes.countByPerfilPadraoId(id);
        if (empresas > 0) {
            throw new RegraDeNegocioException(CodigoErro.EMI_008, perfil.nome(), empresas);
        }
        perfis.delete(perfil);
    }

    PerfilEmissao exigir(UUID id) {
        return perfis.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException(CodigoErro.EMI_001, id));
    }
}
