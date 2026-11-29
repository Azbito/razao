package dev.azbito.razao.emissao.internal;

import java.util.UUID;

import dev.azbito.razao.empresas.DadosEmpresa;
import dev.azbito.razao.empresas.EmpresaConsulta;
import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.RecursoNaoEncontradoException;
import dev.azbito.razao.plataforma.erros.RegraDeNegocioException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ConfiguracaoEmissaoService {

    private final ConfiguracaoEmissaoRepository configuracoes;
    private final PerfilEmissaoService perfis;
    private final NotaFiscalRepository notas;
    private final EmpresaConsulta empresas;

    ConfiguracaoEmissaoService(ConfiguracaoEmissaoRepository configuracoes, PerfilEmissaoService perfis,
                               NotaFiscalRepository notas, EmpresaConsulta empresas) {
        this.configuracoes = configuracoes;
        this.perfis = perfis;
        this.notas = notas;
        this.empresas = empresas;
    }

    @Transactional
    DadosConfiguracao salvar(UUID empresaId, DadosConfiguracao dados) {
        DadosEmpresa empresa = empresas.exigir(empresaId);
        if (dados.perfilPadraoId() != null) {
            perfis.exigir(dados.perfilPadraoId());
        }
        var config = configuracoes.findForUpdateByEmpresaId(empresaId)
            .orElseGet(() -> ConfiguracaoEmissao.nova(empresaId, empresa.escritorioId()));
        if (dados.proximoNumero() != null) {
            int ultimo = notas.ultimoNumero(empresaId, dados.serie()).orElse(0);
            if (dados.proximoNumero() <= ultimo) {
                throw new RegraDeNegocioException(CodigoErro.EMI_009, dados.proximoNumero(), dados.serie(), ultimo);
            }
        }
        config.atualizar(dados);
        return configuracoes.save(config).view();
    }

    @Transactional(readOnly = true)
    DadosConfiguracao buscar(UUID empresaId) {
        empresas.exigir(empresaId);
        return configuracoes.findById(empresaId)
            .map(ConfiguracaoEmissao::view)
            .orElseThrow(() -> new RecursoNaoEncontradoException(CodigoErro.EMI_010, empresaId));
    }
}
