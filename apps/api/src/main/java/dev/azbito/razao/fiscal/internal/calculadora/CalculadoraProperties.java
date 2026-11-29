package dev.azbito.razao.fiscal.internal.calculadora;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param aliquotasPadrao alíquotas nominais usadas quando o item não informa as suas
 *                        (obrigatórias a partir de 2027). Os valores padrão são os dos exemplos
 *                        da própria Receita e geram cálculo marcado como simulado.
 */
@ConfigurationProperties("razao.calculadora")
public record CalculadoraProperties(
    @DefaultValue("http://localhost:8081") URI baseUrl,
    @DefaultValue("2s") Duration connectTimeout,
    @DefaultValue("5s") Duration readTimeout,
    @DefaultValue AliquotasPadrao aliquotasPadrao) {

    public record AliquotasPadrao(
        @DefaultValue("8.8") BigDecimal cbs,
        @DefaultValue("0.05") BigDecimal ibsEstadual,
        @DefaultValue("0.05") BigDecimal ibsMunicipal) {
    }
}
