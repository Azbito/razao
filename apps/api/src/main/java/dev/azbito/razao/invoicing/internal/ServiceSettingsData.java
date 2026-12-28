package dev.azbito.razao.invoicing.internal;

import java.util.Objects;

import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

/**
 * Dados da empresa para emitir NFS-e. O município vem do cadastro da empresa; nome e endereço, o sistema
 * nacional busca no CNPJ.
 *
 * @param municipalRegistration inscrição municipal, só se a prefeitura mantém a empresa no cadastro
 *                              nacional: fora disso a nota é recusada
 * @param nextNumber            número da próxima declaração (DPS). Não pode voltar para um já usado
 * @param microEntrepreneur     microempreendedor individual (só para empresa do Simples)
 * @param sendsIssRate          a nota leva a alíquota do ISS, porque o município não a informou ao sistema nacional
 */
record ServiceSettingsData(
    @Pattern(regexp = "[0-9A-Za-z]{1,15}") String municipalRegistration,
    @Min(1) @Max(49_999) Integer series,
    @Min(1) @Max(999_999_999_999_999L) Long nextNumber,
    Environment environment,
    Boolean microEntrepreneur,
    Boolean sendsIssRate) {

    ServiceSettingsData {
        series = Objects.requireNonNullElse(series, 1);
        environment = Objects.requireNonNullElse(environment, Environment.TEST);
        microEntrepreneur = Objects.requireNonNullElse(microEntrepreneur, false);
        sendsIssRate = Objects.requireNonNullElse(sendsIssRate, false);
    }
}
