package dev.azbito.razao.empresas.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.empresas.Cnpj;
import dev.azbito.razao.empresas.DadosEmpresa;
import dev.azbito.razao.empresas.EmpresaConsulta;
import dev.azbito.razao.empresas.Regime;
import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.RegraDeNegocioException;
import dev.azbito.razao.plataforma.tenancy.TenantContext;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class EmpresaService implements EmpresaConsulta {

    private final EmpresaRepository repositorio;

    EmpresaService(EmpresaRepository repositorio) {
        this.repositorio = repositorio;
    }

    @Transactional
    DadosEmpresa cadastrar(String cnpj, String razaoSocial, String uf, int municipioIbge, Regime regime) {
        Cnpj valido;
        try {
            valido = Cnpj.de(cnpj);
        } catch (IllegalArgumentException e) {
            throw new RegraDeNegocioException(CodigoErro.EMP_002, cnpj);
        }
        if (repositorio.existsByCnpj(valido.valor())) {
            throw new RegraDeNegocioException(CodigoErro.EMP_003, valido.formatado());
        }
        var empresa = new Empresa(TenantContext.exigir(), valido, razaoSocial, uf, municipioIbge, regime);
        return repositorio.save(empresa).dados();
    }

    @Transactional(readOnly = true)
    List<DadosEmpresa> listar() {
        return repositorio.findAllByOrderByRazaoSocialAsc().stream().map(Empresa::dados).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DadosEmpresa> buscar(UUID empresaId) {
        return repositorio.findById(empresaId).map(Empresa::dados);
    }
}
