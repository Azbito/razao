package dev.azbito.razao.invoicing.internal;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;


import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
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
 * @param profileId opcional: sem ele vale o perfil da empresa e, depois, o padrão do escritório
 */
record NewInvoice(
    UUID profileId,
    @NotNull @Valid Recipient recipient,
    @NotEmpty @Size(max = 990) List<@Valid Item> items,
    @Pattern(regexp = "\\d{2}") String paymentMethod,
    @Size(max = 2000) String additionalInformation) {

    /**
     * @param taxId         CPF ou CNPJ, com ou sem pontuação
     * @param stateRegistration vazio = não contribuinte do ICMS; {@code ISENTO} = contribuinte sem inscrição
     */
    record Recipient(
        @NotBlank String taxId,
        @NotBlank @Size(min = 2, max = 60) String name,
        @Pattern(regexp = "\\d{2,14}|ISENTO") String stateRegistration,
        @Email @Size(max = 60) String email,
        @NotNull @Valid Address address) {
    }

    record Address(
        @NotBlank @Size(min = 2, max = 60) String street,
        @NotBlank @Size(max = 60) String number,
        @Size(max = 60) String complement,
        @NotBlank @Size(min = 2, max = 60) String district,
        @NotNull @Min(1_000_000) @Max(9_999_999) Integer cityCode,
        @NotBlank @Size(min = 2, max = 60) String city,
        @NotNull @Pattern(regexp = "[A-Z]{2}") String state,
        @NotNull @Pattern(regexp = "\\d{8}") String postalCode) {
    }

    /**
     * @param gtin                código de barras (8, 12, 13 ou 14 dígitos)
     * @param substitutionCode                código da substituição tributária, exigido nos produtos da lista dela
     * @param activityCode        atividade do Simples; sem ela vale a do perfil
     * @param destinationIcmsRate alíquota interna do estado do cliente para este produto, no DIFAL. Sem ela
     *                            vale a alíquota geral do estado
     * @param destinationFundRate adicional do fundo de pobreza do estado do cliente
     */
    record Item(
        @NotBlank @Size(max = 60) String code,
        @NotBlank @Size(max = 120) String description,
        @NotNull @Pattern(regexp = "\\d{8}") String commodityCode,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 11, fraction = 4) BigDecimal quantity,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 11, fraction = 10) BigDecimal unitPrice,
        @Size(min = 1, max = 6) String unit,
        @Pattern(regexp = "[1-7]\\d{3}") String operationCode,
        @Pattern(regexp = "\\d{3}") String taxSituation,
        @Pattern(regexp = "\\d{6}") String taxClassification,
        @Pattern(regexp = "\\d{8}|\\d{12,14}") String gtin,
        @Pattern(regexp = "\\d{7}") String substitutionCode,
        @Pattern(regexp = "0[1-4]|90") String activityCode,
        @DecimalMin("0") @DecimalMax("100") BigDecimal destinationIcmsRate,
        @DecimalMin("0") @DecimalMax("100") BigDecimal destinationFundRate) {
    }
}
