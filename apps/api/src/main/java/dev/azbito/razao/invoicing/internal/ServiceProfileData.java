package dev.azbito.razao.invoicing.internal;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Um serviço que o escritório cadastra uma vez e as empresas usam nas notas.
 *
 * @param serviceListCode   código de tributação nacional, da lista da LC 116 (6 dígitos)
 * @param cityServiceCode   complemento do município, quando ele usa um
 * @param serviceCode       NBS
 * @param operationIndicator onde a operação acontece para a CBS e o IBS (cIndOp)
 * @param taxClassification classificação da CBS e do IBS (cClassTrib); os 3 primeiros dígitos são a situação
 * @param activityCode      atividade do Simples Nacional, para empresa do Simples
 * @param issRate           alíquota do ISS no município, em percentual. Serve de previsão; a nota só a leva
 *                          quando o município não a informou ao sistema nacional ou o cliente retém o ISS de
 *                          empresa do Simples
 * @param description       texto que aparece na nota; pode mudar em cada emissão
 */
record ServiceProfileData(
    @NotBlank @Size(max = 80) String name,
    @NotNull @Pattern(regexp = "\\d{6}") String serviceListCode,
    @Pattern(regexp = "\\d{3}") String cityServiceCode,
    @NotNull @Pattern(regexp = "\\d{9}") String serviceCode,
    @Pattern(regexp = "\\d{6}") String operationIndicator,
    @Pattern(regexp = "\\d{6}") String taxClassification,
    @Pattern(regexp = "0[1-9]|1[0-4]") String activityCode,
    @NotNull @DecimalMin("0") @DecimalMax("5") @Digits(integer = 1, fraction = 2) BigDecimal issRate,
    @NotBlank @Size(max = 2000) String description) {

    /** Imunidade, isenção e regimes declarados em outro documento: a nota não leva o indicador. */
    private static final Set<String> WITHOUT_INDICATOR = Set.of("400", "410", "820");

    ServiceProfileData {
        taxClassification = Objects.requireNonNullElse(taxClassification, "000001");
    }

    @JsonIgnore
    String taxSituation() {
        return taxClassification.substring(0, 3);
    }

    @JsonIgnore
    boolean needsIndicator() {
        return !WITHOUT_INDICATOR.contains(taxSituation());
    }
}
