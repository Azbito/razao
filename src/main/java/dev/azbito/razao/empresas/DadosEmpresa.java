package dev.azbito.razao.empresas;

import java.util.UUID;

/** Visão somente leitura de uma empresa, exposta para os outros módulos. */
public record DadosEmpresa(
    UUID id,
    UUID escritorioId,
    String cnpj,
    String razaoSocial,
    String uf,
    int municipioIbge,
    Regime regime,
    boolean possuiLogo) {
}
