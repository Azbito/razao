package dev.azbito.razao.contabilidade.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.apuracao.ApuracaoFechada;
import dev.azbito.razao.fiscal.TipoOperacao;
import dev.azbito.razao.fiscal.TotaisTributos;

import org.junit.jupiter.api.Test;

class RegrasContabilizacaoTest {

    private static final TotaisTributos TOTAIS = new TotaisTributos(
        new BigDecimal("1000.00"), new BigDecimal("88.00"), new BigDecimal("0.50"), new BigDecimal("0.50"),
        new BigDecimal("30.00"));

    @Test
    void vendaDebitaClientesPeloTotalECreditaReceitaETributos() {
        var partidas = RegrasContabilizacao.documento(TipoOperacao.SAIDA, TOTAIS);

        assertThat(valor(partidas, PlanoDeContas.CLIENTES, TipoPartida.D)).isEqualByComparingTo("1119.00");
        assertThat(valor(partidas, PlanoDeContas.RECEITA_BRUTA, TipoPartida.C)).isEqualByComparingTo("1000.00");
        assertThat(valor(partidas, PlanoDeContas.CBS_A_RECOLHER, TipoPartida.C)).isEqualByComparingTo("88.00");
        assertThat(valor(partidas, PlanoDeContas.IBS_A_RECOLHER, TipoPartida.C)).isEqualByComparingTo("1.00");
        assertThat(valor(partidas, PlanoDeContas.IS_A_RECOLHER, TipoPartida.C)).isEqualByComparingTo("30.00");
        Lancamento.validar(partidas);
    }

    @Test
    void compraGeraCreditoDeCbsIbsMasNaoDeImpostoSeletivo() {
        var partidas = RegrasContabilizacao.documento(TipoOperacao.ENTRADA, TOTAIS);

        assertThat(valor(partidas, PlanoDeContas.MERCADORIAS, TipoPartida.D)).isEqualByComparingTo("1030.00");
        assertThat(valor(partidas, PlanoDeContas.CBS_A_RECUPERAR, TipoPartida.D)).isEqualByComparingTo("88.00");
        assertThat(valor(partidas, PlanoDeContas.IBS_A_RECUPERAR, TipoPartida.D)).isEqualByComparingTo("1.00");
        assertThat(valor(partidas, PlanoDeContas.FORNECEDORES, TipoPartida.C)).isEqualByComparingTo("1119.00");
        Lancamento.validar(partidas);
    }

    @Test
    void fechamentoCompensaSoOQueTinhaCredito() {
        var fechada = new ApuracaoFechada(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), YearMonth.of(2027, 3),
            new BigDecimal("100.00"), new BigDecimal("30.00"),
            new BigDecimal("10.00"), new BigDecimal("15.00"),
            BigDecimal.ZERO,
            new BigDecimal("70.00"), new BigDecimal("0.00"),
            new BigDecimal("0.00"), new BigDecimal("5.00"));

        var partidas = RegrasContabilizacao.fechamento(fechada);

        assertThat(valor(partidas, PlanoDeContas.CBS_A_RECOLHER, TipoPartida.D)).isEqualByComparingTo("30.00");
        assertThat(valor(partidas, PlanoDeContas.IBS_A_RECOLHER, TipoPartida.D)).isEqualByComparingTo("10.00");
        Lancamento.validar(partidas);
    }

    private static BigDecimal valor(List<NovaPartida> partidas, String conta, TipoPartida tipo) {
        return partidas.stream()
            .filter(p -> p.conta().equals(conta) && p.tipo() == tipo)
            .map(NovaPartida::valor)
            .findFirst()
            .orElseThrow();
    }
}
