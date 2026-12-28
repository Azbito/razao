package dev.azbito.razao.invoicing.internal;

import java.util.Objects;
import java.util.UUID;

import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * O que é da empresa e não muda de nota para nota. UF e código IBGE do município vêm do cadastro
 * da empresa.
 *
 * @param defaultProfileId opcional: sem ele vale o perfil padrão do escritório
 * @param nextNumber  para quem migra de outro emissor; não pode voltar para um número já usado
 * @param microEntrepreneur            microempreendedor individual (só para empresa do Simples)
 */
record InvoiceSettingsData(
    UUID defaultProfileId,
    @NotBlank @Pattern(regexp = "\\d{2,14}|ISENTO") String stateRegistration,
    @NotNull @Valid Address address,
    @Min(0) @Max(999) Integer series,
    @Min(1) @Max(999_999_999) Integer nextNumber,
    Environment environment,
    Boolean microEntrepreneur) {

    InvoiceSettingsData {
        series = Objects.requireNonNullElse(series, 1);
        environment = Objects.requireNonNullElse(environment, Environment.TEST);
        microEntrepreneur = Objects.requireNonNullElse(microEntrepreneur, false);
    }

    record Address(
        @NotBlank @Size(min = 2, max = 60) String street,
        @NotBlank @Size(max = 60) String number,
        @Size(max = 60) String complement,
        @NotBlank @Size(min = 2, max = 60) String district,
        @NotBlank @Size(min = 2, max = 60) String city,
        @NotNull @Pattern(regexp = "\\d{8}") String postalCode) {
    }
}
