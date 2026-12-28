package dev.azbito.razao.fiscal.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import dev.azbito.razao.fiscal.OperationType;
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
 * @param model          55 (NF-e), 65 (NFC-e) ou 91 (NFS-e)
 * @param issuedAt       mantém o offset informado. Sem o {@code @JsonFormat}, o Jackson converte para UTC
 *                        e uma nota de 31/03 às 22h (-03:00) cairia na competência de abril.
 * @param counterparty    fornecedor na compra (obrigatório sem a chave de acesso) e cliente na venda
 * @param ipi             somado ao valor dos itens no total da nota
 * @param icmsSt          somado ao valor dos itens no total da nota
 * @param issWithheld     o cliente desconta o ISS do pagamento e recolhe à prefeitura
 * @param federalWithheld tributos federais que o cliente desconta do pagamento, somados
 * @param competence      dia em que o serviço foi prestado, só na NFS-e: é o mês dela que vale na apuração
 * @param generatesCredit falso para compra que não dá crédito de CBS/IBS, como a de uso pessoal
 */
record NewTaxDocument(
    @NotNull OperationType type,
    @NotNull @Pattern(regexp = "55|65|91") String model,
    @Pattern(regexp = "\\d{6}[0-9A-Z]{12}\\d{26}|[0-9A-Z]{50}") String accessKey,
    @NotBlank @Size(max = 20) String number,
    @NotNull @JsonFormat(without = JsonFormat.Feature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE) OffsetDateTime issuedAt,
    @NotEmpty @Size(max = 990) List<@Valid Item> items,
    @Size(max = 5) String series,
    @Valid Party counterparty,
    @DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal ipi,
    @DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal icmsSt,
    Boolean issWithheld,
    @DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal federalWithheld,
    LocalDate competence,
    Boolean generatesCredit) {

    static final String SERVICE_INVOICE = "91";

    NewTaxDocument {
        accessKey = accessKey == null || accessKey.isBlank() ? null : accessKey.strip();
        number = withoutLeadingZeros(number);
        if ((series == null || series.isBlank()) && accessKey != null && accessKey.matches("\\d{6}[0-9A-Z]{12}\\d{26}")) {
            series = accessKey.substring(22, 25); // a série está na chave
        }
        series = series == null || series.isBlank() ? null : withoutLeadingZeros(series);
        issWithheld = Objects.requireNonNullElse(issWithheld, false);
        generatesCredit = Objects.requireNonNullElse(generatesCredit, true);
    }

    /** "0007" e "7" são a mesma nota: sem isto, a trava de número repetido deixaria passar. */
    private static String withoutLeadingZeros(String value) {
        return value == null ? null : value.strip().replaceFirst("^0+(?=\\d)", "");
    }

    record Party(@Size(max = 18) String taxId, @Size(max = 150) String name) {
    }

    /**
     * @param amount     valor do item na nota, com ICMS, ISS, PIS e COFINS dentro
     * @param rates opcional. A partir de 2027, se ausente, usa a alíquota vigente ({@code tax_rate}).
     * @param icms      ICMS, ISS, PIS e COFINS destacados: saem da base da CBS e do IBS
     * @param serviceListCode código da lista nacional de serviços, que identifica o serviço quando falta a NBS
     * @param activityCode atividade do Simples Nacional ({@code cAtivSN}), só na venda de quem é do Simples
     */
    record Item(
        @NotBlank @Size(max = 500) String description,
        @Pattern(regexp = "\\d{8}") String commodityCode,
        @Pattern(regexp = "\\d{9}") String serviceCode,
        @Pattern(regexp = "\\d{6}") String serviceListCode,
        @NotBlank @Pattern(regexp = "\\d{3}") String taxSituation,
        @NotBlank @Pattern(regexp = "\\d{6}") String taxClassification,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 11, fraction = 4) BigDecimal quantity,
        @NotBlank @Size(max = 6) String unit,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 13, fraction = 2) BigDecimal amount,
        @Valid Rates rates,
        @DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal icms,
        @DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal pis,
        @DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal cofins,
        @DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal iss,
        @Pattern(regexp = "0[1-9]|1[0-4]|90") String activityCode) {

        @JsonIgnore
        @AssertTrue(message = "{validation.commodity-or-service}")
        public boolean isCommodityOrService() {
            return (commodityCode == null) != (serviceCode == null);
        }

        /** Sem atividade informada: revenda de mercadoria (Anexo I) ou serviço do Anexo III. */
        String simplifiedActivity() {
            return activityCode != null ? activityCode : commodityCode != null ? "01" : "07";
        }

        /** Base da CBS e do IBS (LC 214/2025, art. 12, § 2º, V). */
        BigDecimal taxBase() {
            return Stream.of(icms, pis, cofins, iss).filter(Objects::nonNull).reduce(amount, BigDecimal::subtract);
        }
    }

    record Rates(
        @NotNull @DecimalMin("0") BigDecimal cbs,
        @NotNull @DecimalMin("0") BigDecimal ibsState,
        @NotNull @DecimalMin("0") BigDecimal ibsCity) {
    }

    BigDecimal operationAmount() {
        return items.stream().map(Item::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    BigDecimal iss() {
        return items.stream().map(Item::iss).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Dia que decide o mês da apuração e a alíquota: o da emissão ou, no serviço, o da prestação. */
    LocalDate taxDate() {
        return competence == null ? issuedAt.toLocalDate() : competence;
    }

    boolean servicesOnly() {
        return items.stream().allMatch(i -> i.commodityCode() == null);
    }
}
