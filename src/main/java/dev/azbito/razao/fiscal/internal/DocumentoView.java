package dev.azbito.razao.fiscal.internal;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import dev.azbito.razao.fiscal.TipoOperacao;

@JsonInclude(JsonInclude.Include.NON_NULL)
record DocumentoView(
    UUID id,
    UUID empresaId,
    TipoOperacao tipo,
    String modelo,
    String chaveAcesso,
    String numero,
    OffsetDateTime emitidoEm,
    YearMonth competencia,
    BigDecimal valorOperacao,
    BigDecimal cbs,
    BigDecimal ibsUf,
    BigDecimal ibsMunicipio,
    BigDecimal impostoSeletivo,
    BigDecimal valorTotal,
    boolean calculoSimulado,
    List<ItemView> itens) {

    record ItemView(
        int numero,
        String descricao,
        String ncm,
        String nbs,
        String cst,
        @JsonProperty("cClassTrib") String cClassTrib,
        BigDecimal quantidade,
        String unidade,
        BigDecimal valor,
        BigDecimal baseCalculo,
        BigDecimal aliquotaCbs,
        BigDecimal cbs,
        BigDecimal aliquotaIbsUf,
        BigDecimal ibsUf,
        BigDecimal aliquotaIbsMunicipio,
        BigDecimal ibsMunicipio,
        BigDecimal impostoSeletivo,
        String memoriaCalculo) {
    }
}
