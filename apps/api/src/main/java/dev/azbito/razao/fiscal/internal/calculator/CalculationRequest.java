package dev.azbito.razao.fiscal.internal.calculator;

import java.math.BigDecimal;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Entrada do {@code POST /api/calculator/regime-geral} da Calculadora de Tributos (RFB).
 *
 * @param occurredAt data/hora do fato gerador em ISO-8601 com offset (ex.: 2027-03-10T10:00:00-03:00)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CalculationRequest(
    String id,
    @JsonProperty("versao") String version,
    @JsonProperty("dhFatoGerador") String occurredAt,
    @JsonProperty("municipio") int city,
    @JsonProperty("uf") String state,
    @JsonProperty("itens") List<Item> items) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Item(
        @JsonProperty("numero") int number,
        @JsonProperty("ncm") String commodityCode,
        @JsonProperty("nbs") String serviceCode,
        @JsonProperty("cst") String taxSituation,
        @JsonProperty("cClassTrib") String taxClassification,
        @JsonProperty("baseCalculo") BigDecimal taxBase,
        @JsonProperty("quantidade") BigDecimal quantity,
        @JsonProperty("unidade") String unit,
        @JsonProperty("aliquotasNominais") NominalRates nominalRates) {
    }

    /** Obrigatório a partir de 2027 e proibido antes (em 2026 a calculadora usa as alíquotas de referência). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record NominalRates(BigDecimal cbs, @JsonProperty("ibsEstadual") BigDecimal ibsState, @JsonProperty("ibsMunicipal") BigDecimal ibsCity) {
    }
}
