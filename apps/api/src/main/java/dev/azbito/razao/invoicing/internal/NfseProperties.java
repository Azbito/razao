package dev.azbito.razao.invoicing.internal;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param authorizer          {@code simulated} ou {@code sefin}, o emissor nacional
 * @param simulatedProduction o simulador aceita notas de produção, para demonstrar até a contabilidade
 * @param productionUrl       endereço da SEFIN Nacional
 * @param testUrl             endereço da produção restrita
 * @param connectTimeout      conexão
 * @param readTimeout         espera pela resposta
 */
@ConfigurationProperties("razao.nfse")
public record NfseProperties(
    @DefaultValue("simulated") Authorizer authorizer,
    @DefaultValue("false") boolean simulatedProduction,
    @DefaultValue("https://sefin.nfse.gov.br/SefinNacional/") URI productionUrl,
    @DefaultValue("https://sefin.producaorestrita.nfse.gov.br/SefinNacional/") URI testUrl,
    @DefaultValue("10s") Duration connectTimeout,
    @DefaultValue("60s") Duration readTimeout) {

    public enum Authorizer { SIMULATED, SEFIN }
}
