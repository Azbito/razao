package dev.azbito.razao.emissao.internal;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Pedido de emissão. Só o que muda de nota para nota: destinatário e itens. CFOP, unidade e
 * CST/cClassTrib do item podem sobrescrever o perfil; o resto vem dele.
 *
 * @param perfilId opcional: sem ele vale o perfil da empresa e, depois, o padrão do escritório
 */
record NovaNotaFiscal(
    UUID perfilId,
    @NotNull @Valid Destinatario destinatario,
    @NotEmpty @Size(max = 990) List<@Valid Item> itens,
    @Pattern(regexp = "\\d{2}") String formaPagamento,
    @Size(max = 2000) String informacoesComplementares) {

    /**
     * @param documento         CPF ou CNPJ, com ou sem pontuação
     * @param inscricaoEstadual vazio = não contribuinte do ICMS
     */
    record Destinatario(
        @NotBlank String documento,
        @NotBlank @Size(min = 2, max = 60) String nome,
        @Pattern(regexp = "\\d{2,14}") String inscricaoEstadual,
        @Email @Size(max = 60) String email,
        @NotNull @Valid Endereco endereco) {
    }

    record Endereco(
        @NotBlank @Size(min = 2, max = 60) String logradouro,
        @NotBlank @Size(max = 60) String numero,
        @Size(max = 60) String complemento,
        @NotBlank @Size(min = 2, max = 60) String bairro,
        @NotNull @Min(1_000_000) @Max(9_999_999) Integer municipioIbge,
        @NotBlank @Size(min = 2, max = 60) String municipio,
        @NotNull @Pattern(regexp = "[A-Z]{2}") String uf,
        @NotNull @Pattern(regexp = "\\d{8}") String cep) {
    }

    record Item(
        @NotBlank @Size(max = 60) String codigo,
        @NotBlank @Size(max = 120) String descricao,
        @NotNull @Pattern(regexp = "\\d{8}") String ncm,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 11, fraction = 4) BigDecimal quantidade,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 11, fraction = 10) BigDecimal valorUnitario,
        @Size(min = 1, max = 6) String unidade,
        @Pattern(regexp = "[1-7]\\d{3}") String cfop,
        @Pattern(regexp = "\\d{3}") String cst,
        @JsonProperty("cClassTrib") @Pattern(regexp = "\\d{6}") String cClassTrib) {
    }
}
