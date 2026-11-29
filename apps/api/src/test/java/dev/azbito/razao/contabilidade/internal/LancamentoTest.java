package dev.azbito.razao.contabilidade.internal;

import static dev.azbito.razao.contabilidade.internal.NovaPartida.credito;
import static dev.azbito.razao.contabilidade.internal.NovaPartida.debito;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.RegraDeNegocioException;

import org.junit.jupiter.api.Test;

class LancamentoTest {

    private static final UUID ESCRITORIO = UUID.randomUUID();
    private static final UUID EMPRESA = UUID.randomUUID();
    private static final LocalDate HOJE = LocalDate.of(2027, 3, 10);

    @Test
    void lancamentoBalanceadoEhAceito() {
        var l = Lancamento.novo(ESCRITORIO, EMPRESA, HOJE, "Venda", OrigemLancamento.MANUAL, null, List.of(
            debito("1.1.2.01", new BigDecimal("110.00")),
            credito("3.1.1.01", new BigDecimal("100.00")),
            credito("2.1.3.01", new BigDecimal("10.00"))));

        assertThat(l.partidas()).hasSize(3);
        assertThat(l.isNew()).isTrue();
    }

    @Test
    void lancamentoDesbalanceadoEhRejeitado() {
        assertThatThrownBy(() -> Lancamento.novo(ESCRITORIO, EMPRESA, HOJE, "Erro", OrigemLancamento.MANUAL, null, List.of(
                debito("1.1.2.01", new BigDecimal("100.00")),
                credito("3.1.1.01", new BigDecimal("99.99")))))
            .isInstanceOfSatisfying(RegraDeNegocioException.class, e -> {
                assertThat(e.codigo()).isEqualTo(CodigoErro.CTB_002);
                assertThat(e.argumentos()).containsExactly("100.00", "99.99");
            });
    }

    @Test
    void partidasZeradasSaoDescartadas() {
        var l = Lancamento.novo(ESCRITORIO, EMPRESA, HOJE, "Venda sem IS", OrigemLancamento.MANUAL, null, List.of(
            debito("1.1.2.01", new BigDecimal("100.00")),
            credito("3.1.1.01", new BigDecimal("100.00")),
            credito("2.1.3.03", BigDecimal.ZERO)));

        assertThat(l.partidas()).hasSize(2);
    }

    @Test
    void precisaDeDebitoECredito() {
        assertThatThrownBy(() -> Lancamento.novo(ESCRITORIO, EMPRESA, HOJE, "Só débito", OrigemLancamento.MANUAL, null, List.of(
                debito("1.1.1.01", new BigDecimal("10.00")),
                debito("1.1.1.02", new BigDecimal("10.00")))))
            .isInstanceOf(RegraDeNegocioException.class);
    }

    @Test
    void estornoInverteAsPartidasEApontaParaOOriginal() {
        var original = Lancamento.novo(ESCRITORIO, EMPRESA, HOJE, "Venda", OrigemLancamento.MANUAL, null, List.of(
            debito("1.1.2.01", new BigDecimal("50.00")),
            credito("3.1.1.01", new BigDecimal("50.00"))));

        var estorno = original.estornar(HOJE.plusDays(1), "valor errado");
        var view = estorno.view();

        assertThat(view.origem()).isEqualTo(OrigemLancamento.ESTORNO);
        assertThat(view.origemId()).isEqualTo(original.id());
        assertThat(view.partidas())
            .extracting(LancamentoView.PartidaView::conta, LancamentoView.PartidaView::tipo)
            .containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple("1.1.2.01", TipoPartida.C),
                org.assertj.core.groups.Tuple.tuple("3.1.1.01", TipoPartida.D));
    }

    @Test
    void naoEstornaUmEstorno() {
        var original = Lancamento.novo(ESCRITORIO, EMPRESA, HOJE, "Venda", OrigemLancamento.MANUAL, null, List.of(
            debito("1.1.2.01", new BigDecimal("50.00")),
            credito("3.1.1.01", new BigDecimal("50.00"))));
        var estorno = original.estornar(HOJE, "x");

        assertThatThrownBy(() -> estorno.estornar(HOJE, "y"))
            .isInstanceOfSatisfying(RegraDeNegocioException.class, e -> assertThat(e.codigo()).isEqualTo(CodigoErro.CTB_006));
    }
}
