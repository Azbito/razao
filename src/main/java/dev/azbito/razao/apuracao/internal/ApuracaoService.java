package dev.azbito.razao.apuracao.internal;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.UUID;

import dev.azbito.razao.empresas.EmpresaConsulta;
import dev.azbito.razao.fiscal.DocumentoFiscalRegistrado;
import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.RecursoNaoEncontradoException;
import dev.azbito.razao.plataforma.erros.RegraDeNegocioException;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ApuracaoService {

    private final ApuracaoRepository repositorio;
    private final JdbcClient jdbc;
    private final EmpresaConsulta empresas;
    private final ApplicationEventPublisher eventos;

    ApuracaoService(ApuracaoRepository repositorio, JdbcClient jdbc, EmpresaConsulta empresas, ApplicationEventPublisher eventos) {
        this.repositorio = repositorio;
        this.jdbc = jdbc;
        this.empresas = empresas;
        this.eventos = eventos;
    }

    /**
     * Idempotente: o evento pode chegar mais de uma vez (reentrega do outbox, restart).
     * O INSERT ... ON CONFLICT DO NOTHING em {@code apuracao_documento} garante que cada
     * documento entra uma vez só, sem select-then-insert com condição de corrida.
     */
    @Transactional
    void registrarDocumento(DocumentoFiscalRegistrado evento) {
        garantirApuracao(evento.escritorioId(), evento.empresaId(), evento.competencia());
        var apuracao = repositorio
            .findForUpdateByEmpresaIdAndCompetencia(evento.empresaId(), evento.competencia().atDay(1))
            .orElseThrow();

        boolean extemporaneo = apuracao.fechada();
        int inseridos = jdbc.sql("""
                insert into apuracao_documento (documento_id, escritorio_id, apuracao_id, extemporaneo)
                values (:documento, :escritorio, :apuracao, :extemporaneo)
                on conflict (documento_id) do nothing
                """)
            .param("documento", evento.documentoId())
            .param("escritorio", evento.escritorioId())
            .param("apuracao", apuracao.id())
            .param("extemporaneo", extemporaneo)
            .update();

        if (inseridos == 1 && !extemporaneo) {
            apuracao.registrar(evento.tipo(), evento.totais());
        }
        // Documento extemporâneo (competência já fechada) fica registrado para retificação
        // e não altera a apuração fechada.
    }

    @Transactional(readOnly = true)
    ApuracaoView consultar(UUID empresaId, YearMonth competencia) {
        empresas.exigir(empresaId);
        return repositorio.findByEmpresaIdAndCompetencia(empresaId, competencia.atDay(1))
            .map(Apuracao::view)
            .orElseThrow(() -> new RecursoNaoEncontradoException(CodigoErro.APU_001, empresaId, competencia));
    }

    @Transactional
    ApuracaoView fechar(UUID empresaId, YearMonth competencia) {
        empresas.exigir(empresaId);
        repositorio.findByEmpresaIdAndCompetencia(empresaId, competencia.minusMonths(1).atDay(1))
            .filter(anterior -> !anterior.fechada())
            .ifPresent(anterior -> {
                throw new RegraDeNegocioException(CodigoErro.APU_003, anterior.competencia().toString());
            });

        var apuracao = repositorio.findForUpdateByEmpresaIdAndCompetencia(empresaId, competencia.atDay(1))
            .orElseThrow(() -> new RecursoNaoEncontradoException(CodigoErro.APU_001, empresaId, competencia));
        var fechada = apuracao.fechar();

        repositorio.findForUpdateByEmpresaIdAndCompetencia(empresaId, competencia.plusMonths(1).atDay(1))
            .ifPresent(seguinte -> seguinte.atualizarCreditoAnterior(fechada.saldoCredorCbs(), fechada.saldoCredorIbs()));

        eventos.publishEvent(fechada);
        return apuracao.view();
    }

    private void garantirApuracao(UUID escritorioId, UUID empresaId, YearMonth competencia) {
        var anterior = repositorio.findByEmpresaIdAndCompetencia(empresaId, competencia.minusMonths(1).atDay(1))
            .filter(Apuracao::fechada);
        BigDecimal creditoCbs = anterior.map(Apuracao::saldoCredorCbs).orElse(BigDecimal.ZERO);
        BigDecimal creditoIbs = anterior.map(Apuracao::saldoCredorIbs).orElse(BigDecimal.ZERO);

        jdbc.sql("""
                insert into apuracao (id, escritorio_id, empresa_id, competencia, credito_anterior_cbs, credito_anterior_ibs)
                values (:id, :escritorio, :empresa, :competencia, :cbs, :ibs)
                on conflict (empresa_id, competencia) do nothing
                """)
            .param("id", UUID.randomUUID())
            .param("escritorio", escritorioId)
            .param("empresa", empresaId)
            .param("competencia", competencia.atDay(1))
            .param("cbs", creditoCbs)
            .param("ibs", creditoIbs)
            .update();
    }
}
