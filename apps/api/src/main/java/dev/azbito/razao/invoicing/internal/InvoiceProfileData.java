package dev.azbito.razao.invoicing.internal;

import java.math.BigDecimal;
import java.util.Objects;


import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonIgnore;


/**
 * Perfil de emissão: o que se repete em toda nota de um tipo de operação. Campos opcionais têm
 * padrão (finalidade normal, frete por conta de ninguém, boleto, unidade UN, origem nacional,
 * CST 000 / cClassTrib 000001 do IBS/CBS).
 *
 * @param officeDefault usado por empresas sem perfil próprio. Marcar um desmarca o anterior.
 * @param buyerPresence           indPres: 0 não se aplica, 1 presencial, 2 internet, 3 teleatendimento, 9 outros
 * @param freightMode    modFrete: 0 emitente, 1 destinatário, 2 terceiros, 9 sem frete
 * @param paymentMethod     tPag: 01 dinheiro, 03 cartão de crédito, 15 boleto, 17 PIX, 90 sem pagamento
 * @param purpose         só 1 (normal): devolução, complementar e ajuste ainda não são emitidos aqui
 * @param activityCode       cAtivSN, para empresa do Simples: 01 revenda ou indústria (Anexo I), 02 o mesmo sem ICMS,
 *                           03 e 04 Zona Franca (Anexo II), 90 não tributável
 */
record InvoiceProfileData(
    @NotBlank @Size(max = 100) String name,
    Boolean officeDefault,
    @NotBlank @Size(max = 60) String operationDescription,
    @NotNull @Pattern(regexp = "5\\d{3}") String inStateOperationCode,
    @NotNull @Pattern(regexp = "6\\d{3}") String interstateOperationCode,
    @Min(1) @Max(1) Integer purpose,
    Boolean finalConsumer,
    @Pattern(regexp = "[0-59]") String buyerPresence,
    @Pattern(regexp = "[0-49]") String freightMode,
    @Pattern(regexp = "\\d{2}") String paymentMethod,
    @Size(min = 1, max = 6) String defaultUnit,
    @Min(0) @Max(8) Integer goodsOrigin,
    @NotNull @Valid Icms icms,
    @NotNull @Valid Contribution pis,
    @NotNull @Valid Contribution cofins,
    @Valid IbsCbs ibsCbs,
    @Size(max = 2000) String additionalInformation,
    @Pattern(regexp = "0[1-4]|90") String activityCode) {

    InvoiceProfileData {
        officeDefault = Objects.requireNonNullElse(officeDefault, false);
        finalConsumer = Objects.requireNonNullElse(finalConsumer, false);
        purpose = Objects.requireNonNullElse(purpose, 1);
        buyerPresence = Objects.requireNonNullElse(buyerPresence, "9");
        freightMode = Objects.requireNonNullElse(freightMode, "9");
        paymentMethod = Objects.requireNonNullElse(paymentMethod, "15");
        defaultUnit = Objects.requireNonNullElse(defaultUnit, "UN");
        goodsOrigin = Objects.requireNonNullElse(goodsOrigin, 0);
        ibsCbs = Objects.requireNonNullElse(ibsCbs, new IbsCbs("000", "000001"));
    }

    /**
     * CST do regime normal: 00 tributada, 20 com base reduzida, 40 isenta, 41 não tributada, 50 suspensão,
     * 60 já paga por substituição. CSOSN do Simples: 101 com crédito, 102, 103, 300, 400, 500 e 900.
     *
     * @param interstateRate opcional: sem ela vale a regra nacional (4%, 7% ou 12%)
     * @param baseReduction         percentual de redução da base, só no CST 20
     * @param benefitCode           código do benefício fiscal, exigido por alguns estados
     * @param creditRate            CSOSN 101: alíquota de ICMS da faixa do Simples, que o cliente aproveita
     */
    record Icms(
        @NotNull @Pattern(regexp = "00|20|40|41|50|60|101|102|103|300|400|500|900") String taxSituation,
        @DecimalMin("0") @DecimalMax("100") BigDecimal inStateRate,
        @DecimalMin("0") @DecimalMax("100") BigDecimal interstateRate,
        @DecimalMin(value = "0", inclusive = false) @DecimalMax("100") BigDecimal baseReduction,
        @Pattern(regexp = "[0-9A-Z]{8}|[0-9A-Z]{10}|SEM CBENEF") String benefitCode,
        @DecimalMin(value = "0", inclusive = false) @DecimalMax("100") BigDecimal creditRate) {

        boolean taxed() {
            return "00".equals(taxSituation) || "20".equals(taxSituation);
        }

        @JsonIgnore
        @AssertTrue(message = "{validation.rate-required}")
        public boolean isRatesInformed() {
            return !taxed() || inStateRate != null;
        }

        @JsonIgnore
        @AssertTrue(message = "{validation.base-reduction}")
        public boolean isBaseReductionInformed() {
            return !"20".equals(taxSituation) || baseReduction != null;
        }

        @JsonIgnore
        @AssertTrue(message = "{validation.credit-rate}")
        public boolean isCreditRateInformed() {
            return !"101".equals(taxSituation) || creditRate != null;
        }
    }

    /**
     * PIS ou COFINS. CST 01/02 tributado pela alíquota (exige alíquota); 04 a 09 sem incidência; 49 e 99
     * outras saídas, o usual no Simples. Só entram na nota até 28/02/2027, quando deixam de existir.
     */
    record Contribution(
        @NotNull @Pattern(regexp = "01|02|04|05|06|07|08|09|49|99") String taxSituation,
        @DecimalMin("0") @DecimalMax("100") BigDecimal rate) {

        @JsonIgnore
        @AssertTrue(message = "{validation.rate-required}")
        public boolean isRateInformed() {
            return !("01".equals(taxSituation) || "02".equals(taxSituation)) || rate != null;
        }
    }

    record IbsCbs(
        @NotNull @Pattern(regexp = "\\d{3}") String taxSituation,
        @NotNull @Pattern(regexp = "\\d{6}") String taxClassification) {
    }
}
