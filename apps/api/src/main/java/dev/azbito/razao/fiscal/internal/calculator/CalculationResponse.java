package dev.azbito.razao.fiscal.internal.calculator;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Saída do {@code POST /regime-geral}. Os nomes seguem os grupos do leiaute da NF-e
 * ({@code IBSCBS}, {@code gIBSCBS}, {@code gCBS}...) e os valores vêm como texto ("247.30"),
 * por isso os campos são {@code String} e a conversão para {@code BigDecimal} fica no mapeador.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CalculationResponse(@JsonProperty("objetos") List<TaxedObject> objects, Total total) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TaxedObject(int nObj, @JsonProperty("tribCalc") ObjectTaxes taxes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ObjectTaxes(@JsonProperty("IS") SelectiveTaxGroup is, @JsonProperty("IBSCBS") IbsCbsGroup ibsCbs) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SelectiveTaxGroup(
        @JsonProperty("CSTIS") String taxSituation,
        @JsonProperty("cClassTribIS") String taxClassification,
        @JsonProperty("vBCIS") String taxBase,
        @JsonProperty("pIS") String rate,
        @JsonProperty("vIS") String amount,
        @JsonProperty("memoriaCalculo") String calculationNote) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record IbsCbsGroup(
        @JsonProperty("CST") String taxSituation,
        @JsonProperty("cClassTrib") String taxClassification,
        @JsonProperty("gIBSCBS") Amounts amounts,
        @JsonProperty("memoriaCalculo") Notes note) {
    }

    /** Desde a 1.7.3 a memória de CBS e IBS vem neste grupo; antes vinha dentro de cada {@link Portion}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Notes(
        String cbs,
        @JsonProperty("ibsUF") String ibsState,
        @JsonProperty("ibsMun") String ibsCity) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Amounts(
        @JsonProperty("vBC") String taxBase,
        @JsonProperty("gIBSUF") Portion ibsState,
        @JsonProperty("gIBSMun") Portion ibsCity,
        @JsonProperty("vIBS") String ibsAmount,
        @JsonProperty("gCBS") Portion cbs) {
    }

    /** gIBSUF, gIBSMun e gCBS têm o mesmo formato, só muda o sufixo dos campos. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Portion(
        @JsonAlias({"pIBSUF", "pIBSMun", "pCBS"}) String rate,
        @JsonAlias({"vIBSUF", "vIBSMun", "vCBS"}) String amount,
        @JsonProperty("gRed") Reduction reduction,
        @JsonProperty("memoriaCalculo") String calculationNote) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Reduction(@JsonProperty("pRedAliq") String reductionPercentage, @JsonProperty("pAliqEfet") String effectiveRate) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Total(@JsonProperty("tribCalc") TotalTaxes taxes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TotalTaxes(@JsonProperty("ISTot") SelectiveTaxTotal is, @JsonProperty("IBSCBSTot") IbsCbsTotal ibsCbs) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SelectiveTaxTotal(@JsonProperty("vIS") String amount) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record IbsCbsTotal(
        @JsonProperty("vBCIBSCBS") String taxBase,
        @JsonProperty("gIBS") IbsTotal ibs,
        @JsonProperty("gCBS") TotalAmount cbs) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record IbsTotal(
        @JsonProperty("gIBSUF") TotalAmount state,
        @JsonProperty("gIBSMun") TotalAmount city,
        @JsonProperty("vIBS") String amount) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TotalAmount(@JsonAlias({"vIBSUF", "vIBSMun", "vCBS"}) String amount) {
    }
}
