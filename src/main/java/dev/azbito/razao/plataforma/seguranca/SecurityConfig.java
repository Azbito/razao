package dev.azbito.razao.plataforma.seguranca;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.EscritorDeProblema;
import dev.azbito.razao.plataforma.tenancy.TenantFilter;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.SecurityFilterChain;

/**
 * API stateless protegida por JWT do Keycloak.
 * <ul>
 *   <li>{@code CONTADOR}: lê e escreve.</li>
 *   <li>{@code AUDITOR}: só leitura.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    @Bean
    SecurityFilterChain api(HttpSecurity http, EscritorDeProblema problemas) throws Exception {
        AuthenticationEntryPoint naoAutenticado = naoAutenticado(problemas);
        AccessDeniedHandler semPermissao = semPermissao(problemas);
        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health/**", "/actuator/info", "/actuator/prometheus").permitAll()
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                // Sem isso o denyAll também bloqueia o forward para /error e o erro original se perde.
                .requestMatchers("/error").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/error-codes").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/**").hasAnyRole("CONTADOR", "AUDITOR")
                .requestMatchers("/api/**").hasRole("CONTADOR")
                .anyRequest().denyAll())
            .oauth2ResourceServer(rs -> rs
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                .authenticationEntryPoint(naoAutenticado)
                .accessDeniedHandler(semPermissao))
            .exceptionHandling(e -> e.authenticationEntryPoint(naoAutenticado).accessDeniedHandler(semPermissao))
            .addFilterAfter(new TenantFilter(problemas), BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    /** 401 com o header WWW-Authenticate padrão do OAuth2 e corpo Problem Details (AUT-001). */
    private static AuthenticationEntryPoint naoAutenticado(EscritorDeProblema problemas) {
        var padrao = new BearerTokenAuthenticationEntryPoint();
        return (request, response, ex) -> {
            padrao.commence(request, response, ex);
            problemas.escrever(request, response, CodigoErro.AUT_001);
        };
    }

    /** 403 por papel insuficiente (AUT-002). */
    private static AccessDeniedHandler semPermissao(EscritorDeProblema problemas) {
        var padrao = new BearerTokenAccessDeniedHandler();
        return (request, response, ex) -> {
            padrao.handle(request, response, ex);
            problemas.escrever(request, response, CodigoErro.AUT_002);
        };
    }

    /** Converte {@code realm_access.roles} do Keycloak em {@code ROLE_*}. */
    static JwtAuthenticationConverter jwtAuthenticationConverter() {
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(SecurityConfig::papeisDoRealm);
        return converter;
    }

    static Collection<GrantedAuthority> papeisDoRealm(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        return roles.stream()
            .map(String::valueOf)
            .map(r -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + r.toUpperCase()))
            .toList();
    }
}
