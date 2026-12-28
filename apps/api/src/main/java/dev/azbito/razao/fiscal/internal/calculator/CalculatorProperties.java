package dev.azbito.razao.fiscal.internal.calculator;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Endereço e prazos da calculadora. As alíquotas ficam na tabela {@code tax_rate}, com vigência. */
@ConfigurationProperties("razao.calculator")
public record CalculatorProperties(
    @DefaultValue("http://localhost:8081") URI baseUrl,
    @DefaultValue("2s") Duration connectTimeout,
    @DefaultValue("5s") Duration readTimeout) {
}
