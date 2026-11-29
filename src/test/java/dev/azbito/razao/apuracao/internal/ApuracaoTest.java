package dev.azbito.razao.apuracao.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.UUID;

import dev.azbito.razao.fiscal.TipoOperacao;
import dev.azbito.razao.fiscal.TotaisTributos;
import dev.azbito.razao.plataforma.erros.RegraDeNegocioException;

import org.junit.jupiter.api.Test;

class ApuracaoTest {

    private static TotaisTributos tributos(String cbs, String ibsUf, String ibsMun, String is) {
        return new TotaisTributos(new BigDecimal("1000"), new BigDecimal(cbs), new BigDecimal(ibsUf),
            new BigDecimal(ibsMun), new BigDecimal(is));
    }

    private static Apuracao nova(String creditoAnteriorCbs) {
        return Apuracao.nova(UUID.randomUUID(), UUID.randomUUID(), YearMonth.of(2027, 3),
            new BigDecimal(creditoAnteriorCbs), BigDecimal.ZERO);
    }

    @Test
    void debitoMenosCreditoDaOValorARecolher() {
        var a = nova("0");
        a.registrar(TipoOperacao.SAIDA, tributos("88.00", "0.50", "0.50", "30.00"));
        a.registrar(TipoOperacao.ENTRADA, tributos("44.00", "0.25", "0.25", "15.00"));

        assertThat(a.cbsARecolher()).isEqualByComparingTo("44.00");
        assertThat(a.ibsARecolher()).isEqualByComparingTo("0.50");
        assertThat(a.saldoCredorCbs()).isEqualByComparingTo("0");
        assertThat(a.view().impostoSeletivo()).as("IS de compra não gera crédito").isEqualByComparingTo("30.00");
    }

    @Test
    void creditoMaiorQueDebitoViraSaldoCredor() {
        var a = nova("10.00");
        a.registrar(TipoOperacao.SAIDA, tributos("50.00", "0", "0", "0"));
        a.registrar(TipoOperacao.ENTRADA, tributos("45.00", "0", "0", "0"));

        assertThat(a.cbsARecolher()).isEqualByComparingTo("0");
        assertThat(a.saldoCredorCbs()).isEqualByComparingTo("5.00");
    }

    @Test
    void fechamentoGeraEventoEBloqueiaNovosRegistros() {
        var a = nova("0");
        a.registrar(TipoOperacao.SAIDA, tributos("88.00", "0.50", "0.50", "0"));

        var evento = a.fechar();

        assertThat(evento.cbsARecolher()).isEqualByComparingTo("88.00");
        assertThat(evento.cbsCompensada()).isEqualByComparingTo("0");
        assertThatThrownBy(() -> a.registrar(TipoOperacao.SAIDA, tributos("1", "0", "0", "0")))
            .isInstanceOf(RegraDeNegocioException.class);
    }
}
