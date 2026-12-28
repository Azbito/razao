package dev.azbito.razao.taxauthority.internal;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param mode           {@code simulated} responde com as notas daqui; {@code live} fala com a Receita
 * @param baseUrl        API da apuração da CBS (produção ou produção restrita)
 * @param tokenUrl       onde a credencial vira token de acesso
 * @param connectTimeout conexão com a Receita
 * @param readTimeout    espera pela resposta
 */
@ConfigurationProperties("razao.tax-authority")
record AuthorityProperties(
    @DefaultValue("simulated") Mode mode,
    @DefaultValue("https://api.receitafederal.gov.br/apuracao-cbs/v2/") URI baseUrl,
    @DefaultValue("https://api.receitafederal.gov.br/token") URI tokenUrl,
    @DefaultValue("10s") Duration connectTimeout,
    @DefaultValue("60s") Duration readTimeout) {

    enum Mode { SIMULATED, LIVE }
}
