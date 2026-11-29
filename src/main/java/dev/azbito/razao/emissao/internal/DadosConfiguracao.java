package dev.azbito.razao.emissao.internal;

import java.util.Objects;
import java.util.UUID;

import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Ambiente;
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
 * @param perfilPadraoId opcional: sem ele vale o perfil padrão do escritório
 * @param proximoNumero  para quem migra de outro emissor; não pode voltar para um número já usado
 */
record DadosConfiguracao(
    UUID perfilPadraoId,
    @NotBlank @Pattern(regexp = "\\d{2,14}|ISENTO") String inscricaoEstadual,
    @NotNull @Valid Endereco endereco,
    @Min(0) @Max(999) Integer serie,
    @Min(1) @Max(999_999_999) Integer proximoNumero,
    Ambiente ambiente) {

    DadosConfiguracao {
        serie = Objects.requireNonNullElse(serie, 1);
        ambiente = Objects.requireNonNullElse(ambiente, Ambiente.HOMOLOGACAO);
    }

    record Endereco(
        @NotBlank @Size(min = 2, max = 60) String logradouro,
        @NotBlank @Size(max = 60) String numero,
        @Size(max = 60) String complemento,
        @NotBlank @Size(min = 2, max = 60) String bairro,
        @NotBlank @Size(min = 2, max = 60) String municipio,
        @NotNull @Pattern(regexp = "\\d{8}") String cep) {
    }
}
