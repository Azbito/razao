package dev.azbito.razao.fiscal.internal.calculator;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

/** Usa uma resposta real da calculadora (fixture copiada do repositório da Receita). */
class CalculationMapperTest {

    private static CalculationResponse response;

    @BeforeAll
    static void load() throws IOException {
        try (InputStream in = CalculationMapperTest.class.getResourceAsStream("/calculator/multiple-items-response.json")) {
            response = JsonMapper.builder().build().readValue(in, CalculationResponse.class);
        }
    }

    private static CalculationResponse read(String body) {
        return JsonMapper.builder().build().readValue(body, CalculationResponse.class);
    }

    @Test
    void totalsComeFromTheOfficialGroup() {
        var r = CalculationMapper.map(response, new BigDecimal("39554.20"), true);

        assertThat(r.simulated()).isTrue();
        assertThat(r.items()).hasSize(262);
        assertThat(r.totals().cbs()).isEqualByComparingTo("779.14");
        assertThat(r.totals().ibsState()).isEqualByComparingTo("5.96");
        assertThat(r.totals().ibsCity()).isEqualByComparingTo("4.33");
        assertThat(r.totals().selectiveTax()).isEqualByComparingTo("4257.00");
    }

    @Test
    void itemWithSelectiveTax() {
        var item = CalculationMapper.map(response, BigDecimal.ONE, false).item(1).orElseThrow();

        assertThat(item.taxSituation()).isEqualTo("000");
        assertThat(item.taxBase()).isEqualByComparingTo("247.30");
        assertThat(item.cbsRate()).isEqualByComparingTo("8.40");
        assertThat(item.cbs()).isEqualByComparingTo("20.77");
        assertThat(item.selectiveTax()).isEqualByComparingTo("47.30");
        assertThat(item.calculationNote()).contains("CBS:").contains("IS:");
    }

    /** Formato que a versão 1.7.3 devolve: a memória de CBS e IBS num objeto do grupo IBSCBS. */
    @Test
    void calculationNoteInTheIbsCbsGroup() {
        var item = CalculationMapper.map(read("""
            {"objetos":[{"nObj":1,"tribCalc":{"IBSCBS":{"CST":"000","cClassTrib":"000001",
              "gIBSCBS":{"vBC":"10.00","gIBSUF":{"pIBSUF":"0.05","vIBSUF":"0.01"},
                "gIBSMun":{"pIBSMun":"0.05","vIBSMun":"0.00"},"gCBS":{"pCBS":"8.80","vCBS":"0.88"}},
              "memoriaCalculo":{"cbs":"texto da CBS","ibsUF":"texto do estado"}}}}]}
            """), BigDecimal.TEN, true).item(1).orElseThrow();

        assertThat(item.calculationNote()).as("município sem memória não vira 'null'")
            .isEqualTo("CBS: texto da CBS\nIBS UF: texto do estado");
    }

    @Test
    void reducedItemUsesTheEffectiveRate() {
        var item = CalculationMapper.map(response, BigDecimal.ONE, false).item(13).orElseThrow();

        assertThat(item.taxClassification()).isEqualTo("011001");
        assertThat(item.cbsRate()).as("8,40% com redução de 60%").isEqualByComparingTo("3.36");
        assertThat(item.cbs()).isEqualByComparingTo("6.72");
        assertThat(item.ibsStateRate()).isEqualByComparingTo("0.02");
        // gRed vai para o XML da NF-e: nominal + percentual de redução
        assertThat(item.cbsReduction().nominalRate()).isEqualByComparingTo("8.40");
        assertThat(item.cbsReduction().percentage()).isEqualByComparingTo("60.00");
    }

    @Test
    void itemWithoutReductionHasNoReductionGroup() {
        var item = CalculationMapper.map(response, BigDecimal.ONE, false).item(1).orElseThrow();
        assertThat(item.cbsRate()).isEqualByComparingTo("8.40");
        assertThat(item.cbsReduction()).isNull();
    }
}
