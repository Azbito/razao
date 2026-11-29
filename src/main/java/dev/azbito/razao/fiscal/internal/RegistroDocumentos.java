package dev.azbito.razao.fiscal.internal;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.empresas.DadosEmpresa;
import dev.azbito.razao.empresas.EmpresaConsulta;
import dev.azbito.razao.empresas.Regime;
import dev.azbito.razao.fiscal.internal.calculadora.CalculadoraProperties;
import dev.azbito.razao.fiscal.internal.calculadora.CalculadoraTributos;
import dev.azbito.razao.fiscal.internal.calculadora.OperacaoCalculo;
import dev.azbito.razao.fiscal.internal.calculadora.ResultadoCalculo;
import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.DependenciaIndisponivelException;
import dev.azbito.razao.plataforma.erros.RecursoNaoEncontradoException;
import dev.azbito.razao.plataforma.erros.RegraDeNegocioException;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

/**
 * Registra documentos fiscais.
 * <p>
 * A chamada HTTP à calculadora acontece <b>fora</b> da transação do banco: uma calculadora
 * lenta não segura conexão do pool. Só depois do cálculo abre a transação que grava o
 * documento e publica o evento (outbox).
 */
@Service
class RegistroDocumentos {

    /** A partir deste ano a calculadora exige alíquotas nominais informadas. */
    static final int ANO_ALIQUOTAS_INFORMADAS = 2027;

    private final DocumentoFiscalRepository repositorio;
    private final EmpresaConsulta empresas;
    private final CalculadoraTributos calculadora;
    private final CalculadoraProperties props;
    private final ApplicationEventPublisher eventos;
    private final TransactionTemplate transacao;

    RegistroDocumentos(DocumentoFiscalRepository repositorio, EmpresaConsulta empresas, CalculadoraTributos calculadora,
                       CalculadoraProperties props, ApplicationEventPublisher eventos, TransactionTemplate transacao) {
        this.repositorio = repositorio;
        this.empresas = empresas;
        this.calculadora = calculadora;
        this.props = props;
        this.eventos = eventos;
        this.transacao = transacao;
    }

    DocumentoView registrar(UUID empresaId, NovoDocumento entrada) {
        DadosEmpresa empresa = exigirRegimeRegular(empresaId);
        verificarDuplicidade(empresaId, entrada);
        UUID documentoId = UUID.randomUUID();
        ResultadoCalculo resultado = calcular(empresa, documentoId, entrada);
        return transacao.execute(_ -> gravar(documentoId, empresa, entrada, resultado).view(true));
    }

    /** Só calcula, sem gravar. Usado na emissão de NF-e, antes de montar o XML. */
    ResultadoCalculo calcular(UUID empresaId, UUID documentoId, NovoDocumento entrada) {
        return calcular(exigirRegimeRegular(empresaId), documentoId, entrada);
    }

    /** Grava com um cálculo já feito. Roda na transação do chamador. */
    UUID registrarCalculado(UUID empresaId, NovoDocumento entrada, ResultadoCalculo resultado) {
        DadosEmpresa empresa = exigirRegimeRegular(empresaId);
        verificarDuplicidade(empresaId, entrada);
        UUID documentoId = UUID.randomUUID();
        return gravar(documentoId, empresa, entrada, resultado).id();
    }

    private DocumentoFiscal gravar(UUID documentoId, DadosEmpresa empresa, NovoDocumento entrada, ResultadoCalculo resultado) {
        var documento = DocumentoFiscal.registrar(documentoId, empresa.escritorioId(), empresa.id(), entrada, resultado);
        repositorio.save(documento);
        eventos.publishEvent(documento.eventoRegistrado());
        return documento;
    }

    private ResultadoCalculo calcular(DadosEmpresa empresa, UUID documentoId, NovoDocumento entrada) {
        try {
            return calculadora.calcular(montarOperacao(documentoId, empresa, entrada), entrada.valorOperacao());
        } catch (ResourceAccessException | HttpServerErrorException e) {
            throw new DependenciaIndisponivelException(CodigoErro.FIS_003, e);
        }
    }

    private DadosEmpresa exigirRegimeRegular(UUID empresaId) {
        DadosEmpresa empresa = empresas.exigir(empresaId);
        if (empresa.regime() != Regime.REGULAR) {
            throw new RegraDeNegocioException(CodigoErro.FIS_005);
        }
        return empresa;
    }

    private void verificarDuplicidade(UUID empresaId, NovoDocumento entrada) {
        if (entrada.chaveAcesso() != null && repositorio.existsByEmpresaIdAndChaveAcesso(empresaId, entrada.chaveAcesso())) {
            throw new RegraDeNegocioException(CodigoErro.FIS_004, entrada.chaveAcesso());
        }
    }

    @Transactional(readOnly = true)
    List<DocumentoView> listar(UUID empresaId, YearMonth competencia) {
        empresas.exigir(empresaId);
        LocalDate inicio = competencia.atDay(1);
        return repositorio.findByEmpresaIdAndCompetenciaOrderByEmitidoEmAsc(empresaId, inicio).stream()
            .map(d -> d.view(false))
            .toList();
    }

    @Transactional(readOnly = true)
    DocumentoView detalhar(UUID documentoId) {
        return repositorio.findById(documentoId)
            .map(d -> d.view(true))
            .orElseThrow(() -> new RecursoNaoEncontradoException(CodigoErro.FIS_001, documentoId));
    }

    OperacaoCalculo montarOperacao(UUID documentoId, DadosEmpresa empresa, NovoDocumento entrada) {
        boolean informarAliquotas = entrada.emitidoEm().getYear() >= ANO_ALIQUOTAS_INFORMADAS;
        var itens = new ArrayList<OperacaoCalculo.Item>();
        for (int i = 0; i < entrada.itens().size(); i++) {
            var item = entrada.itens().get(i);
            itens.add(new OperacaoCalculo.Item(
                i + 1, item.ncm(), item.nbs(), item.cst(), item.cClassTrib(),
                item.valor(), item.quantidade(), item.unidade(),
                informarAliquotas ? aliquotas(item) : null));
        }
        return new OperacaoCalculo(
            documentoId.toString().replace("-", ""),
            "1.0.0",
            entrada.emitidoEm().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
            empresa.municipioIbge(),
            empresa.uf(),
            List.copyOf(itens));
    }

    private OperacaoCalculo.AliquotasNominais aliquotas(NovoDocumento.Item item) {
        if (item.aliquotas() != null) {
            var a = item.aliquotas();
            return new OperacaoCalculo.AliquotasNominais(a.cbs(), a.ibsEstadual(), a.ibsMunicipal());
        }
        var p = props.aliquotasPadrao();
        return new OperacaoCalculo.AliquotasNominais(p.cbs(), p.ibsEstadual(), p.ibsMunicipal());
    }
}
