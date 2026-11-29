package dev.azbito.razao.emissao.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.empresas.DadosEmpresa;
import dev.azbito.razao.empresas.Regime;
import dev.azbito.razao.fiscal.TotaisTributos;
import dev.azbito.razao.fiscal.TributosCalculados;

import org.junit.jupiter.api.Test;

/** O perfil preenche o que o pedido não informa; o pedido sobrescreve item a item. */
class PreparadorDeNotaTest {

    private final PreparadorDeNota preparador = new PreparadorDeNota();
    private final UUID escritorio = UUID.randomUUID();
    private final DadosEmpresa empresa = new DadosEmpresa(UUID.randomUUID(), escritorio, "11222333000181",
        "Mercadinho Tatuí", "SP", 3554003, Regime.REGULAR, false);

    private final PerfilEmissao perfil = PerfilEmissao.criar(escritorio, new DadosPerfil(
        "Venda - Lucro Presumido SP", true, "Venda de mercadoria", "5102", "6102",
        null, null, null, null, null, null, null,
        new DadosPerfil.Icms("00", new BigDecimal("18"), new BigDecimal("12")),
        new DadosPerfil.Contribuicao("01", new BigDecimal("0.65")),
        new DadosPerfil.Contribuicao("01", new BigDecimal("3.00")),
        null, "Empresa optante pelo Lucro Presumido"));

    @Test
    void vendaInterestadualUsaCfop6EAliquotaInterestadual() {
        var nota = preparar(pedido("PR", null), configuracao());
        var item = nota.itens().getFirst();

        assertThat(nota.interestadual()).isTrue();
        assertThat(item.cfop()).isEqualTo("6102");
        assertThat(item.icms().aliquota()).isEqualByComparingTo("12");
        assertThat(item.icms().valor()).isEqualByComparingTo("144.00");
        assertThat(item.pis().valor()).isEqualByComparingTo("7.80");
        assertThat(item.cofins().valor()).isEqualByComparingTo("36.00");
        assertThat(item.unidade()).isEqualTo("UN");
        assertThat(nota.formaPagamento()).isEqualTo("15");
        assertThat(nota.modalidadeFrete()).isEqualTo(9);
        assertThat(nota.informacoesComplementares()).isEqualTo("Empresa optante pelo Lucro Presumido | Pedido 123");
    }

    @Test
    void vendaDentroDoEstadoUsaCfop5EAliquotaInterna() {
        var item = preparar(pedido("SP", null), configuracao()).itens().getFirst();
        assertThat(item.cfop()).isEqualTo("5102");
        assertThat(item.icms().valor()).isEqualByComparingTo("216.00");
    }

    @Test
    void itemPodeSobrescreverOCfopDoPerfil() {
        var item = preparar(pedido("SP", "5405"), configuracao()).itens().getFirst();
        assertThat(item.cfop()).isEqualTo("5405");
    }

    @Test
    void numeroESerieVemDaConfiguracaoEEntramNaChave() {
        var nota = preparar(pedido("SP", null), configuracao());
        assertThat(nota.numero()).isEqualTo(7);
        assertThat(nota.chave().valor()).startsWith("35").contains("11222333000181" + "55" + "002" + "000000007");
        assertThat(nota.codigoNumerico()).isNotEqualTo(7);
    }

    @Test
    void itensTributaveisUsamCstECClassTribDoPerfil() {
        var itens = preparador.itensTributaveis(perfil, pedido("SP", null));
        assertThat(itens.getFirst().cst()).isEqualTo("000");
        assertThat(itens.getFirst().cClassTrib()).isEqualTo("000001");
        assertThat(itens.getFirst().valor()).isEqualByComparingTo("1200.00");
    }

    private dev.azbito.razao.emissao.internal.nfe.NotaPreparada preparar(NovaNotaFiscal pedido, ConfiguracaoEmissao config) {
        var parcela = new TributosCalculados.Parcela(new BigDecimal("8.80"), null, new BigDecimal("8.80"), new BigDecimal("105.60"));
        var zero = new TributosCalculados.Parcela(BigDecimal.ZERO, null, BigDecimal.ZERO, BigDecimal.ZERO);
        var tributos = new TributosCalculados(List.of(new TributosCalculados.Item(1, "000", "000001",
            new BigDecimal("1200.00"), parcela, zero, zero, BigDecimal.ZERO, "")), TotaisTributos.ZERO, true);
        return preparador.preparar(empresa, config, perfil, pedido, OffsetDateTime.parse("2026-11-29T10:00:00-03:00"), tributos);
    }

    private static ConfiguracaoEmissao configuracao() {
        var config = ConfiguracaoEmissao.nova(UUID.randomUUID(), UUID.randomUUID());
        config.atualizar(new DadosConfiguracao(null, "123456789012",
            new DadosConfiguracao.Endereco("Rua XV de Novembro", "100", null, "Centro", "Tatuí", "18270000"), 2, 7, null));
        return config;
    }

    private static NovaNotaFiscal pedido(String uf, String cfop) {
        return new NovaNotaFiscal(null,
            new NovaNotaFiscal.Destinatario("11.444.777/0001-61", "Cliente", null, null,
                new NovaNotaFiscal.Endereco("Av. Brasil", "200", null, "Centro", "PR".equals(uf) ? 4106902 : 3550308,
                    "PR".equals(uf) ? "Curitiba" : "São Paulo", uf, "80010000")),
            List.of(new NovaNotaFiscal.Item("ARZ-01", "Arroz tipo 1", "10063021", new BigDecimal("2"),
                new BigDecimal("600"), null, cfop, null, null)),
            null, "Pedido 123");
    }
}
