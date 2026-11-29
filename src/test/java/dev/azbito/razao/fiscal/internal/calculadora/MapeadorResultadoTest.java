package dev.azbito.razao.fiscal.internal.calculadora;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

/** Usa uma resposta real da calculadora (fixture copiada do repositório da Receita). */
class MapeadorResultadoTest {

    private static RespostaCalculo resposta;

    @BeforeAll
    static void carregar() throws IOException {
        try (InputStream in = MapeadorResultadoTest.class.getResourceAsStream("/calculadora/resposta-varios-itens.json")) {
            resposta = JsonMapper.builder().build().readValue(in, RespostaCalculo.class);
        }
    }

    @Test
    void totaisVemDoGrupoOficialDaCalculadora() {
        var r = MapeadorResultado.mapear(resposta, new BigDecimal("39554.20"), true);

        assertThat(r.simulado()).isTrue();
        assertThat(r.itens()).hasSize(262);
        assertThat(r.totais().cbs()).isEqualByComparingTo("779.14");
        assertThat(r.totais().ibsUf()).isEqualByComparingTo("5.96");
        assertThat(r.totais().ibsMunicipio()).isEqualByComparingTo("4.33");
        assertThat(r.totais().impostoSeletivo()).isEqualByComparingTo("4257.00");
    }

    @Test
    void itemComImpostoSeletivo() {
        var item = MapeadorResultado.mapear(resposta, BigDecimal.ONE, false).item(1).orElseThrow();

        assertThat(item.cst()).isEqualTo("000");
        assertThat(item.baseCalculo()).isEqualByComparingTo("247.30");
        assertThat(item.aliquotaCbs()).isEqualByComparingTo("8.40");
        assertThat(item.cbs()).isEqualByComparingTo("20.77");
        assertThat(item.impostoSeletivo()).isEqualByComparingTo("47.30");
        assertThat(item.memoriaCalculo()).contains("CBS:").contains("IS:");
    }

    @Test
    void itemComReducaoUsaAliquotaEfetiva() {
        var item = MapeadorResultado.mapear(resposta, BigDecimal.ONE, false).item(13).orElseThrow();

        assertThat(item.cClassTrib()).isEqualTo("011001");
        assertThat(item.aliquotaCbs()).as("8,40% com redução de 60%").isEqualByComparingTo("3.36");
        assertThat(item.cbs()).isEqualByComparingTo("6.72");
        assertThat(item.aliquotaIbsUf()).isEqualByComparingTo("0.02");
        // gRed vai para o XML da NF-e: nominal + percentual de redução
        assertThat(item.reducaoCbs().aliquotaNominal()).isEqualByComparingTo("8.40");
        assertThat(item.reducaoCbs().percentual()).isEqualByComparingTo("60.00");
    }

    @Test
    void itemSemReducaoNaoTemGrupoDeReducao() {
        var item = MapeadorResultado.mapear(resposta, BigDecimal.ONE, false).item(1).orElseThrow();
        assertThat(item.aliquotaCbs()).isEqualByComparingTo("8.40");
        assertThat(item.reducaoCbs()).isNull();
    }
}
