package dev.azbito.razao.fiscal.internal.calculadora;

import java.math.BigDecimal;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Entrada do {@code POST /api/calculadora/regime-geral} da Calculadora de Tributos (RFB).
 *
 * @param dhFatoGerador data/hora do fato gerador em ISO-8601 com offset (ex.: 2027-03-10T10:00:00-03:00)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record OperacaoCalculo(
    String id,
    String versao,
    String dhFatoGerador,
    int municipio,
    String uf,
    List<Item> itens) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Item(
        int numero,
        String ncm,
        String nbs,
        String cst,
        @JsonProperty("cClassTrib") String cClassTrib,
        BigDecimal baseCalculo,
        BigDecimal quantidade,
        String unidade,
        AliquotasNominais aliquotasNominais) {
    }

    /** Obrigatório a partir de 2027 e proibido antes (em 2026 a calculadora usa as alíquotas de referência). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AliquotasNominais(BigDecimal cbs, BigDecimal ibsEstadual, BigDecimal ibsMunicipal) {
    }
}
