package dev.azbito.razao.fiscal.internal;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import dev.azbito.razao.fiscal.TipoOperacao;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Comando de registro de documento fiscal.
 *
 * @param modelo    55 (NF-e) ou 65 (NFC-e)
 * @param emitidoEm mantém o offset informado. Sem o {@code @JsonFormat}, o Jackson converte para UTC
 *                  e uma nota de 31/03 às 22h (-03:00) cairia na competência de abril.
 */
record NovoDocumento(
    @NotNull TipoOperacao tipo,
    @NotNull @Pattern(regexp = "55|65") String modelo,
    @Pattern(regexp = "\\d{6}[0-9A-Z]{12}\\d{26}") String chaveAcesso,
    @NotBlank String numero,
    @NotNull @JsonFormat(without = JsonFormat.Feature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE) OffsetDateTime emitidoEm,
    @NotEmpty @Size(max = 990) List<@Valid Item> itens) {

    /**
     * @param aliquotas opcional. A partir de 2027, se ausente, usa {@code razao.calculadora.aliquotas-padrao}.
     */
    record Item(
        @NotBlank String descricao,
        @Pattern(regexp = "\\d{8}") String ncm,
        @Pattern(regexp = "\\d{9}") String nbs,
        @NotBlank @Pattern(regexp = "\\d{3}") String cst,
        @JsonProperty("cClassTrib") @NotBlank @Pattern(regexp = "\\d{6}") String cClassTrib,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 11, fraction = 4) BigDecimal quantidade,
        @NotBlank String unidade,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 13, fraction = 2) BigDecimal valor,
        @Valid Aliquotas aliquotas) {

        @AssertTrue(message = "{validacao.ncm-ou-nbs}")
        public boolean isNcmOuNbs() {
            return (ncm == null) != (nbs == null);
        }
    }

    record Aliquotas(
        @NotNull @DecimalMin("0") BigDecimal cbs,
        @NotNull @DecimalMin("0") BigDecimal ibsEstadual,
        @NotNull @DecimalMin("0") BigDecimal ibsMunicipal) {
    }

    BigDecimal valorOperacao() {
        return itens.stream().map(Item::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
