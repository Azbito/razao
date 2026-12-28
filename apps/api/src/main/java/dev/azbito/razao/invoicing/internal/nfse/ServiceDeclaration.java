package dev.azbito.razao.invoicing.internal.nfse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;

import org.jspecify.annotations.Nullable;

/**
 * Declaração de Prestação de Serviço (DPS): tudo o que vai no XML, já resolvido. O sistema nacional calcula
 * o ISS, a CBS e o IBS em cima dela e devolve a NFS-e.
 *
 * @param competence            dia em que o serviço foi prestado
 * @param cityCode              município de quem emite (código do IBGE)
 * @param placeCityCode         município onde o serviço foi prestado
 */
public record ServiceDeclaration(
    Environment environment,
    OffsetDateTime issuedAt,
    LocalDate competence,
    int series,
    long number,
    int cityCode,
    Provider provider,
    Customer customer,
    int placeCityCode,
    Service service,
    Amounts amounts,
    @Nullable String additionalInformation) {

    /** Situação de quem emite perante o Simples Nacional, com o código do leiaute ({@code opSimpNac}). */
    public enum Regime {
        REGULAR(1), MICRO_ENTREPRENEUR(2), SIMPLIFIED(3);

        final int code;

        Regime(int code) {
            this.code = code;
        }
    }

    /** @param municipalRegistration nula quando a prefeitura não mantém a empresa no cadastro nacional */
    public record Provider(String taxId, @Nullable String municipalRegistration, Regime regime) {
    }

    public record Customer(String taxId, @Nullable String municipalRegistration, String name, Address address, @Nullable String phone,
                           @Nullable String email) {
    }

    public record Address(int cityCode, String postalCode, String street, String number, @Nullable String complement, String district) {
    }

    /**
     * @param listCode           código de tributação nacional: item, subitem e desdobro da lista da LC 116
     * @param cityServiceCode    complemento do município, quando ele usa
     * @param code               NBS
     * @param operationIndicator onde a operação acontece para o IBS; nulo quando a classificação não tributa
     */
    public record Service(String listCode, @Nullable String cityServiceCode, String code, String description,
                          @Nullable String operationIndicator, String taxSituation, String taxClassification) {
    }

    /**
     * @param issRate         alíquota do ISS; nula quando é o município que a informa ao sistema nacional
     * @param contributions   CSLL, PIS e COFINS retidos na fonte, somados
     * @param approximate     tributos aproximados da Lei 12.741, no regime regular
     * @param simplifiedRate  alíquota efetiva do Simples, no lugar deles
     */
    public record Amounts(BigDecimal amount, BigDecimal discount, boolean issWithheld, @Nullable BigDecimal issRate,
                          BigDecimal contributions, BigDecimal socialSecurity, BigDecimal incomeTax,
                          @Nullable ApproximateTaxes approximate, @Nullable BigDecimal simplifiedRate) {
    }

    public record ApproximateTaxes(BigDecimal federal, BigDecimal state, BigDecimal city) {
    }

    /** Identifica a declaração no sistema nacional: mandar duas vezes a mesma não gera duas notas. */
    public String id() {
        return "DPS%07d2%s%05d%015d".formatted(cityCode, provider.taxId(), series, number);
    }
}
