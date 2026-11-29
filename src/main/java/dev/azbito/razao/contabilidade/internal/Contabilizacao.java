package dev.azbito.razao.contabilidade.internal;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.apuracao.ApuracaoFechada;
import dev.azbito.razao.empresas.EmpresaConsulta;
import dev.azbito.razao.fiscal.DocumentoFiscalRegistrado;
import dev.azbito.razao.fiscal.TipoOperacao;
import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.RecursoNaoEncontradoException;
import dev.azbito.razao.plataforma.erros.RegraDeNegocioException;
import dev.azbito.razao.plataforma.tenancy.TenantContext;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Contabilizacao {

    private final LancamentoRepository lancamentos;
    private final ContaRepository contas;
    private final EmpresaConsulta empresas;

    Contabilizacao(LancamentoRepository lancamentos, ContaRepository contas, EmpresaConsulta empresas) {
        this.lancamentos = lancamentos;
        this.contas = contas;
        this.empresas = empresas;
    }

    /** Idempotente: um documento gera no máximo um lançamento (unique em origem + origem_id). */
    @Transactional
    void contabilizarDocumento(DocumentoFiscalRegistrado e) {
        if (lancamentos.existsByOrigemAndOrigemId(OrigemLancamento.DOCUMENTO_FISCAL, e.documentoId())) {
            return;
        }
        String historico = "%s NF %s".formatted(e.tipo() == TipoOperacao.SAIDA ? "Venda" : "Compra", e.numero());
        lancamentos.save(Lancamento.novo(e.escritorioId(), e.empresaId(), e.dataEmissao(), historico,
            OrigemLancamento.DOCUMENTO_FISCAL, e.documentoId(), RegrasContabilizacao.documento(e.tipo(), e.totais())));
    }

    @Transactional
    void contabilizarFechamento(ApuracaoFechada e) {
        var partidas = RegrasContabilizacao.fechamento(e).stream().filter(p -> !p.zerada()).toList();
        if (partidas.isEmpty() || lancamentos.existsByOrigemAndOrigemId(OrigemLancamento.APURACAO, e.apuracaoId())) {
            return;
        }
        lancamentos.save(Lancamento.novo(e.escritorioId(), e.empresaId(), e.competencia().atEndOfMonth(),
            "Compensação CBS/IBS - apuração " + e.competencia(), OrigemLancamento.APURACAO, e.apuracaoId(), partidas));
    }

    @Transactional
    LancamentoView lancarManual(UUID empresaId, LocalDate data, String historico, List<NovaPartida> partidas) {
        empresas.exigir(empresaId);
        exigirContasAnaliticas(partidas);
        var lancamento = Lancamento.novo(TenantContext.exigir(), empresaId, data, historico,
            OrigemLancamento.MANUAL, null, partidas);
        return lancamentos.save(lancamento).view();
    }

    @Transactional
    LancamentoView estornar(UUID lancamentoId, LocalDate data, String motivo) {
        var original = lancamentos.findById(lancamentoId)
            .orElseThrow(() -> new RecursoNaoEncontradoException(CodigoErro.CTB_001, lancamentoId));
        if (lancamentos.existsByOrigemAndOrigemId(OrigemLancamento.ESTORNO, lancamentoId)) {
            throw new RegraDeNegocioException(CodigoErro.CTB_007, lancamentoId.toString());
        }
        return lancamentos.save(original.estornar(data, motivo)).view();
    }

    @Transactional(readOnly = true)
    List<LancamentoView> listar(UUID empresaId, LocalDate inicio, LocalDate fim) {
        empresas.exigir(empresaId);
        return lancamentos.findByEmpresaIdAndDataBetweenOrderByDataAscCriadoEmAsc(empresaId, inicio, fim).stream()
            .map(Lancamento::view)
            .toList();
    }

    @Transactional(readOnly = true)
    List<Conta.ContaView> planoDeContas() {
        return contas.findAllByOrderByCodigoAsc().stream().map(Conta::view).toList();
    }

    private void exigirContasAnaliticas(List<NovaPartida> partidas) {
        var codigos = new HashSet<String>();
        partidas.forEach(p -> codigos.add(p.conta()));
        var encontradas = contas.findByCodigoIn(codigos);
        encontradas.stream().filter(c -> !c.analitica()).findFirst().ifPresent(c -> {
            throw new RegraDeNegocioException(CodigoErro.CTB_008, c.codigo());
        });
        encontradas.forEach(c -> codigos.remove(c.codigo()));
        if (!codigos.isEmpty()) {
            throw new RegraDeNegocioException(CodigoErro.CTB_009, String.join(", ", new java.util.TreeSet<>(codigos)));
        }
    }
}
