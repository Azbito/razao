package dev.azbito.razao.taxauthority.internal;

import java.time.Clock;

import dev.azbito.razao.fiscal.AuthorityStatement;
import dev.azbito.razao.platform.secrets.SecretBox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
class AuthorityConfig {

    private static final Logger log = LoggerFactory.getLogger(AuthorityConfig.class);

    @Bean
    AuthorityGateway authorityGateway(AuthorityProperties props, RestClient.Builder builder, AuthorityStatement statement,
                                      SecretBox secrets, Clock clock) {
        if (props.mode() == AuthorityProperties.Mode.SIMULATED) {
            log.warn("Receita simulada: o extrato e o DARF são montados com as notas registradas aqui.");
            return new SimulatedAuthority(statement, clock);
        }
        secrets.requireRealKey("Falar com a Receita");
        return new HttpAuthority(builder, props);
    }
}
