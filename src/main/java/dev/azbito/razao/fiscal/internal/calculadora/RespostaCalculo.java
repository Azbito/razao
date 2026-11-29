package dev.azbito.razao.fiscal.internal.calculadora;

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
public record RespostaCalculo(List<Objeto> objetos, Total total) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Objeto(@JsonProperty("nObj") int nObj, @JsonProperty("tribCalc") TribCalc tribCalc) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TribCalc(@JsonProperty("IS") GrupoIs is, @JsonProperty("IBSCBS") GrupoIbsCbs ibsCbs) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GrupoIs(
        @JsonProperty("CSTIS") String cst,
        @JsonProperty("cClassTribIS") String cClassTrib,
        @JsonProperty("vBCIS") String baseCalculo,
        @JsonProperty("pIS") String aliquota,
        @JsonProperty("vIS") String valor,
        @JsonProperty("memoriaCalculo") String memoriaCalculo) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GrupoIbsCbs(
        @JsonProperty("CST") String cst,
        @JsonProperty("cClassTrib") String cClassTrib,
        @JsonProperty("gIBSCBS") Valores valores) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Valores(
        @JsonProperty("vBC") String baseCalculo,
        @JsonProperty("gIBSUF") Parcela ibsUf,
        @JsonProperty("gIBSMun") Parcela ibsMunicipio,
        @JsonProperty("vIBS") String valorIbs,
        @JsonProperty("gCBS") Parcela cbs) {
    }

    /** gIBSUF, gIBSMun e gCBS têm o mesmo formato, só muda o sufixo dos campos. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Parcela(
        @JsonAlias({"pIBSUF", "pIBSMun", "pCBS"}) String aliquota,
        @JsonAlias({"vIBSUF", "vIBSMun", "vCBS"}) String valor,
        @JsonProperty("gRed") Reducao reducao,
        @JsonProperty("memoriaCalculo") String memoriaCalculo) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Reducao(@JsonProperty("pRedAliq") String percentualReducao, @JsonProperty("pAliqEfet") String aliquotaEfetiva) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Total(@JsonProperty("tribCalc") TribCalcTotal tribCalc) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TribCalcTotal(@JsonProperty("ISTot") IsTotal is, @JsonProperty("IBSCBSTot") IbsCbsTotal ibsCbs) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record IsTotal(@JsonProperty("vIS") String valor) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record IbsCbsTotal(
        @JsonProperty("vBCIBSCBS") String baseCalculo,
        @JsonProperty("gIBS") IbsTotal ibs,
        @JsonProperty("gCBS") ValorTotal cbs) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record IbsTotal(
        @JsonProperty("gIBSUF") ValorTotal uf,
        @JsonProperty("gIBSMun") ValorTotal municipio,
        @JsonProperty("vIBS") String valor) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ValorTotal(@JsonAlias({"vIBSUF", "vIBSMun", "vCBS"}) String valor) {
    }
}
