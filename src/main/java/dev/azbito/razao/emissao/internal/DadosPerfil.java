package dev.azbito.razao.emissao.internal;

import java.math.BigDecimal;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonProperty;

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

/**
 * Perfil de emissão: o que se repete em toda nota de um tipo de operação. Campos opcionais têm
 * padrão (finalidade normal, frete por conta de ninguém, boleto, unidade UN, origem nacional,
 * CST 000 / cClassTrib 000001 do IBS/CBS).
 *
 * @param padraoDoEscritorio usado por empresas sem perfil próprio. Marcar um desmarca o anterior.
 * @param presenca           indPres: 0 não se aplica, 1 presencial, 2 internet, 3 teleatendimento, 9 outros
 * @param modalidadeFrete    modFrete: 0 emitente, 1 destinatário, 2 terceiros, 9 sem frete
 * @param formaPagamento     tPag: 01 dinheiro, 03 cartão de crédito, 15 boleto, 17 PIX, 90 sem pagamento
 */
record DadosPerfil(
    @NotBlank @Size(max = 100) String nome,
    Boolean padraoDoEscritorio,
    @NotBlank @Size(max = 60) String naturezaOperacao,
    @NotNull @Pattern(regexp = "5\\d{3}") String cfopInterno,
    @NotNull @Pattern(regexp = "6\\d{3}") String cfopInterestadual,
    @Min(1) @Max(4) Integer finalidade,
    Boolean consumidorFinal,
    @Pattern(regexp = "[0-59]") String presenca,
    @Pattern(regexp = "[0-49]") String modalidadeFrete,
    @Pattern(regexp = "\\d{2}") String formaPagamento,
    @Size(min = 1, max = 6) String unidadePadrao,
    @Min(0) @Max(8) Integer origemMercadoria,
    @NotNull @Valid Icms icms,
    @NotNull @Valid Contribuicao pis,
    @NotNull @Valid Contribuicao cofins,
    @Valid IbsCbs ibsCbs,
    @Size(max = 2000) String informacoesComplementares) {

    DadosPerfil {
        padraoDoEscritorio = Objects.requireNonNullElse(padraoDoEscritorio, false);
        consumidorFinal = Objects.requireNonNullElse(consumidorFinal, false);
        finalidade = Objects.requireNonNullElse(finalidade, 1);
        presenca = Objects.requireNonNullElse(presenca, "9");
        modalidadeFrete = Objects.requireNonNullElse(modalidadeFrete, "9");
        formaPagamento = Objects.requireNonNullElse(formaPagamento, "15");
        unidadePadrao = Objects.requireNonNullElse(unidadePadrao, "UN");
        origemMercadoria = Objects.requireNonNullElse(origemMercadoria, 0);
        ibsCbs = Objects.requireNonNullElse(ibsCbs, new IbsCbs("000", "000001"));
    }

    /** CST 00 tributada (exige as duas alíquotas); 40 isenta, 41 não tributada, 50 suspensão. */
    record Icms(
        @NotNull @Pattern(regexp = "00|40|41|50") String cst,
        @DecimalMin("0") @DecimalMax("100") BigDecimal aliquotaInterna,
        @DecimalMin("0") @DecimalMax("100") BigDecimal aliquotaInterestadual) {

        @AssertTrue(message = "{validacao.aliquota-obrigatoria}")
        public boolean isAliquotasInformadas() {
            return !"00".equals(cst) || (aliquotaInterna != null && aliquotaInterestadual != null);
        }
    }

    /** PIS ou COFINS. CST 01/02 tributado pela alíquota (exige alíquota); 04 a 09 sem incidência. */
    record Contribuicao(
        @NotNull @Pattern(regexp = "01|02|04|05|06|07|08|09") String cst,
        @DecimalMin("0") @DecimalMax("100") BigDecimal aliquota) {

        @AssertTrue(message = "{validacao.aliquota-obrigatoria}")
        public boolean isAliquotaInformada() {
            return !("01".equals(cst) || "02".equals(cst)) || aliquota != null;
        }
    }

    record IbsCbs(
        @NotNull @Pattern(regexp = "\\d{3}") String cst,
        @JsonProperty("cClassTrib") @NotNull @Pattern(regexp = "\\d{6}") String cClassTrib) {
    }
}
