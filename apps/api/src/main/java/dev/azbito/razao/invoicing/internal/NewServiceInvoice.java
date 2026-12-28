package dev.azbito.razao.invoicing.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Pedido de NFS-e. Os códigos do serviço vêm do cadastro dele.
 *
 * @param competence      dia em que o serviço foi prestado; sem ele, hoje
 * @param placeCityCode   município onde foi prestado; sem ele, o da empresa
 * @param description     sem ela vale o texto do cadastro do serviço
 * @param discount        desconto que não depende de condição
 * @param issWithheld     o cliente retém o ISS e o recolhe
 * @param contributions   CSLL, PIS e COFINS que o cliente retém, somados
 * @param incomeTax       IRRF
 * @param socialSecurity  INSS
 */
record NewServiceInvoice(
    @NotNull UUID profileId,
    @NotNull @Valid Customer customer,
    LocalDate competence,
    @Min(1_000_000) @Max(9_999_999) Integer placeCityCode,
    @Size(max = 2000) String description,
    @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 13, fraction = 2) BigDecimal amount,
    @DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal discount,
    Boolean issWithheld,
    @DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal contributions,
    @DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal incomeTax,
    @DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal socialSecurity,
    @Size(max = 2000) String additionalInformation) {

    NewServiceInvoice {
        discount = Objects.requireNonNullElse(discount, BigDecimal.ZERO);
        issWithheld = Objects.requireNonNullElse(issWithheld, false);
        contributions = Objects.requireNonNullElse(contributions, BigDecimal.ZERO);
        incomeTax = Objects.requireNonNullElse(incomeTax, BigDecimal.ZERO);
        socialSecurity = Objects.requireNonNullElse(socialSecurity, BigDecimal.ZERO);
    }

    /** @param taxId CPF ou CNPJ, com ou sem pontuação */
    record Customer(
        @NotBlank String taxId,
        @NotBlank @Size(max = 150) String name,
        @Pattern(regexp = "[0-9A-Za-z]{1,15}") String municipalRegistration,
        @Email @Size(max = 80) String email,
        @Pattern(regexp = "\\d{6,20}") String phone,
        @NotNull @Valid Address address) {
    }

    record Address(
        @NotBlank @Size(max = 255) String street,
        @NotBlank @Size(max = 60) String number,
        @Size(max = 156) String complement,
        @NotBlank @Size(max = 60) String district,
        @NotNull @Min(1_000_000) @Max(9_999_999) Integer cityCode,
        @NotNull @Pattern(regexp = "\\d{8}") String postalCode) {
    }
}
