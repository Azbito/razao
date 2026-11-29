package dev.azbito.razao.emissao.internal;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import dev.azbito.razao.emissao.internal.nfe.AssinadorXml;
import dev.azbito.razao.emissao.internal.nfe.AutorizadorNfe;
import dev.azbito.razao.emissao.internal.nfe.DocumentoFederal;
import dev.azbito.razao.emissao.internal.nfe.MontadorXmlNfe;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada;
import dev.azbito.razao.emissao.internal.nfe.Xml;
import dev.azbito.razao.empresas.DadosEmpresa;
import dev.azbito.razao.empresas.EmpresaConsulta;
import dev.azbito.razao.fiscal.NotaEmitida;
import dev.azbito.razao.fiscal.ServicoFiscal;
import dev.azbito.razao.fiscal.TotaisTributos;
import dev.azbito.razao.fiscal.TributosCalculados;
import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.DependenciaIndisponivelException;
import dev.azbito.razao.plataforma.erros.RecursoNaoEncontradoException;
import dev.azbito.razao.plataforma.erros.RegraDeNegocioException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Emite NF-e.
 * <ol>
 *   <li>Resolve o perfil (pedido → empresa → padrão do escritório) e valida o destinatário.</li>
 *   <li>Calcula CBS/IBS na calculadora da Receita, <b>fora</b> da transação.</li>
 *   <li>Na transação: trava a numeração da empresa, monta e assina o XML, envia ao autorizador.
 *       Autorizada: avança o número, grava a nota e registra o documento de saída (que dispara
 *       contabilização e apuração pelo outbox). Rejeitada: rollback, o número não é consumido.</li>
 * </ol>
 * O envio à SEFAZ acontece com a linha da numeração travada de propósito: é o que garante
 * sequência sem buracos (ver ADR 0006).
 */
@Service
class EmissaoNotaFiscal {

    private static final Logger log = LoggerFactory.getLogger(EmissaoNotaFiscal.class);
    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private final EmpresaConsulta empresas;
    private final ConfiguracaoEmissaoRepository configuracoes;
    private final PerfilEmissaoRepository perfis;
    private final NotaFiscalRepository notas;
    private final ServicoFiscal fiscal;
    private final PreparadorDeNota preparador;
    private final MontadorXmlNfe montador;
    private final AssinadorXml assinador;
    private final AutorizadorNfe autorizador;
    private final TransactionTemplate transacao;
    private final Clock relogio;

    EmissaoNotaFiscal(EmpresaConsulta empresas, ConfiguracaoEmissaoRepository configuracoes,
                      PerfilEmissaoRepository perfis, NotaFiscalRepository notas, ServicoFiscal fiscal,
                      PreparadorDeNota preparador, MontadorXmlNfe montador, AssinadorXml assinador,
                      AutorizadorNfe autorizador, TransactionTemplate transacao, Clock relogio) {
        this.empresas = empresas;
        this.configuracoes = configuracoes;
        this.perfis = perfis;
        this.notas = notas;
        this.fiscal = fiscal;
        this.preparador = preparador;
        this.montador = montador;
        this.assinador = assinador;
        this.autorizador = autorizador;
        this.transacao = transacao;
        this.relogio = relogio;
    }

    NotaFiscal.NotaFiscalView emitir(UUID empresaId, NovaNotaFiscal pedido) {
        var contexto = contexto(empresaId, pedido);
        OffsetDateTime emitidaEm = OffsetDateTime.now(relogio.withZone(FUSO)).truncatedTo(ChronoUnit.SECONDS);
        var itens = preparador.itensTributaveis(contexto.perfil(), pedido);
        TributosCalculados tributos = fiscal.calcular(empresaId, emitidaEm, itens);

        return transacao.execute(_ -> {
            var config = configuracoes.findForUpdateByEmpresaId(empresaId)
                .orElseThrow(() -> new RegraDeNegocioException(CodigoErro.EMI_002, empresaId));
            NotaPreparada nota = preparador.preparar(contexto.empresa(), config, contexto.perfil(), pedido, emitidaEm, tributos);
            var doc = montador.montar(nota);
            assinador.assinar(doc);

            AutorizadorNfe.Retorno retorno;
            try {
                retorno = autorizador.autorizar(Xml.escrever(doc));
            } catch (RuntimeException e) {
                throw new DependenciaIndisponivelException(CodigoErro.EMI_007, e);
            }
            if (!retorno.autorizada()) {
                log.info("NF-e {} série {} da empresa {} rejeitada: {} {}", nota.numero(), nota.serie(), empresaId,
                    retorno.codigoStatus(), retorno.motivo());
                throw new RegraDeNegocioException(CodigoErro.EMI_004,
                    List.of(Map.of("status", retorno.codigoStatus(), "motivo", retorno.motivo())),
                    retorno.codigoStatus(), retorno.motivo());
            }

            config.avancarNumero();
            BigDecimal valorTotal = MontadorXmlNfe.valorNota(nota);
            UUID documentoId = fiscal.registrarSaidaEmitida(empresaId, new NotaEmitida(
                nota.chave().valor(), String.valueOf(nota.numero()), emitidaEm, itens, tributos));
            var autorizada = NotaFiscal.autorizada(contexto.empresa().escritorioId(), empresaId, contexto.perfil().id(),
                documentoId, nota, valorTotal, tributos.totais(), retorno);
            notas.save(autorizada);
            log.info("NF-e {} autorizada, protocolo {}", nota.chave(), retorno.protocolo());
            return autorizada.view();
        });
    }

    /** Mostra o que seria emitido (perfil aplicado, CFOP, todos os tributos) sem numerar nem enviar. */
    PreviaNota previa(UUID empresaId, NovaNotaFiscal pedido) {
        var contexto = contexto(empresaId, pedido);
        OffsetDateTime emitidaEm = OffsetDateTime.now(relogio.withZone(FUSO)).truncatedTo(ChronoUnit.SECONDS);
        var tributos = fiscal.calcular(empresaId, emitidaEm, preparador.itensTributaveis(contexto.perfil(), pedido));
        var nota = preparador.preparar(contexto.empresa(), contexto.config(), contexto.perfil(), pedido, emitidaEm, tributos);
        return new PreviaNota(contexto.perfil().id(), contexto.perfil().nome(), nota.naturezaOperacao(), nota.serie(),
            nota.numero(), nota.ambiente(), nota.interestadual(), nota.itens(), MontadorXmlNfe.valorNota(nota),
            tributos.totais(), tributos.simulado());
    }

    @Transactional(readOnly = true)
    List<NotaFiscal.NotaFiscalView> listar(UUID empresaId, YearMonth competencia) {
        empresas.exigir(empresaId);
        return notas.findByEmpresaIdAndCompetenciaOrderByNumeroAsc(empresaId, competencia.atDay(1)).stream()
            .map(NotaFiscal::view)
            .toList();
    }

    @Transactional(readOnly = true)
    NotaFiscal.NotaFiscalView buscar(UUID id) {
        return exigir(id).view();
    }

    /** O nfeProc: NF-e assinada + protocolo. É o arquivo que se guarda por 5 anos e se envia ao cliente. */
    @Transactional(readOnly = true)
    XmlAutorizado xml(UUID id) {
        var nota = exigir(id);
        return new XmlAutorizado(nota.chaveAcesso() + "-procNFe.xml", nota.xml());
    }

    private NotaFiscal exigir(UUID id) {
        return notas.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException(CodigoErro.EMI_005, id));
    }

    private Contexto contexto(UUID empresaId, NovaNotaFiscal pedido) {
        String documento = DocumentoFederal.normalizar(pedido.destinatario().documento());
        boolean valido = documento.length() == 11 ? DocumentoFederal.cpfValido(documento) : DocumentoFederal.cnpjValido(documento);
        if (!valido) {
            throw new RegraDeNegocioException(CodigoErro.EMI_006, pedido.destinatario().documento());
        }
        return transacao.execute(status -> {
            status.setRollbackOnly();
            DadosEmpresa empresa = empresas.exigir(empresaId);
            var config = configuracoes.findById(empresaId)
                .orElseThrow(() -> new RegraDeNegocioException(CodigoErro.EMI_002, empresaId));
            PerfilEmissao perfil = perfil(pedido.perfilId(), config);
            return new Contexto(empresa, config, perfil);
        });
    }

    private PerfilEmissao perfil(UUID pedido, ConfiguracaoEmissao config) {
        if (pedido != null) {
            return perfis.findById(pedido).orElseThrow(() -> new RecursoNaoEncontradoException(CodigoErro.EMI_001, pedido));
        }
        if (config.perfilPadraoId() != null) {
            return perfis.findById(config.perfilPadraoId()).orElseThrow();
        }
        return perfis.findByPadraoTrue().orElseThrow(() -> new RegraDeNegocioException(CodigoErro.EMI_003));
    }

    private record Contexto(DadosEmpresa empresa, ConfiguracaoEmissao config, PerfilEmissao perfil) {
    }

    record XmlAutorizado(String nomeArquivo, String conteudo) {
    }

    /**
     * @param numero próximo número; pode mudar até a emissão
     */
    record PreviaNota(
        UUID perfilId,
        String perfilNome,
        String naturezaOperacao,
        int serie,
        int numero,
        NotaPreparada.Ambiente ambiente,
        boolean interestadual,
        List<NotaPreparada.Item> itens,
        BigDecimal valorProdutos,
        TotaisTributos tributosReforma,
        boolean calculoSimulado) {
    }
}
