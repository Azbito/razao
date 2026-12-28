package dev.azbito.razao.companies;

import java.util.UUID;

/**
 * Visão somente leitura de uma empresa, exposta para os outros módulos.
 *
 * @param recoversIcms      o ICMS da compra vira crédito (contribuinte do ICMS fora do Simples)
 * @param recoversPisCofins PIS e COFINS da compra viram crédito (regime não cumulativo, em geral lucro real)
 */
public record CompanyInfo(
    UUID id,
    UUID tenantId,
    String taxId,
    String legalName,
    String state,
    int cityCode,
    Regime regime,
    boolean hasLogo,
    boolean recoversIcms,
    boolean recoversPisCofins) {

    /** Raiz do CNPJ: matriz e filiais têm a mesma, e apuram juntas. */
    public String taxIdRoot() {
        return taxId.substring(0, 8);
    }

    /** Número de ordem do estabelecimento: a matriz costuma ser 0001. */
    public String establishment() {
        return taxId.substring(8, 12);
    }
}
