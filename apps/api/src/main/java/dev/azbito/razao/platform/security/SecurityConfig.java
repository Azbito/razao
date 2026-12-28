package dev.azbito.razao.platform.security;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ProblemWriter;
import dev.azbito.razao.platform.idempotency.IdempotencyFilter;
import dev.azbito.razao.platform.idempotency.IdempotencyStore;
import dev.azbito.razao.platform.tenancy.TenantFilter;

import org.springframework.beans.factory.annotation.Value;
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
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

/**
 * API stateless protegida por JWT do Keycloak.
 * Aqui só se exige o login. O que cada pessoa pode fazer vem do cadastro da equipe
 * ({@code platform.access}) e é repetido pelo Row Level Security no banco.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    @Bean
    SecurityFilterChain api(HttpSecurity http, ProblemWriter problems, IdempotencyStore idempotency,
                            @Value("${management.server.port:-1}") int managementPort) throws Exception {
        AuthenticationEntryPoint unauthenticated = unauthenticated(problems);
        AccessDeniedHandler forbidden = forbidden(problems);
        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                // Métricas só na porta de gestão, que fica dentro da rede do cluster e não é publicada.
                .requestMatchers(request -> request.getLocalPort() == managementPort).permitAll()
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                // Sem isso o denyAll também bloqueia o forward para /error e o erro original se perde.
                .requestMatchers("/error").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/error-codes").permitAll()
                .requestMatchers("/api/**").authenticated()
                .anyRequest().denyAll())
            .oauth2ResourceServer(rs -> rs
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                .authenticationEntryPoint(unauthenticated)
                .accessDeniedHandler(forbidden))
            .exceptionHandling(e -> e.authenticationEntryPoint(unauthenticated).accessDeniedHandler(forbidden))
            .addFilterAfter(new TenantFilter(problems), BearerTokenAuthenticationFilter.class)
            // Depois da autorização: quem não pode escrever não ocupa chave.
            .addFilterAfter(new IdempotencyFilter(idempotency, problems), AuthorizationFilter.class);
        return http.build();
    }

    /** 401 com o header WWW-Authenticate padrão do OAuth2 e corpo Problem Details (AUT-001). */
    private static AuthenticationEntryPoint unauthenticated(ProblemWriter problems) {
        var standard = new BearerTokenAuthenticationEntryPoint();
        return (request, response, ex) -> {
            standard.commence(request, response, ex);
            problems.write(request, response, ErrorCode.AUT_001);
        };
    }

    /** 403 por papel insuficiente (AUT-002). */
    private static AccessDeniedHandler forbidden(ProblemWriter problems) {
        var standard = new BearerTokenAccessDeniedHandler();
        return (request, response, ex) -> {
            standard.handle(request, response, ex);
            problems.write(request, response, ErrorCode.AUT_002);
        };
    }

    /** Converte {@code realm_access.roles} do Keycloak em {@code ROLE_*}. */
    static JwtAuthenticationConverter jwtAuthenticationConverter() {
        var convert = new JwtAuthenticationConverter();
        convert.setJwtGrantedAuthoritiesConverter(SecurityConfig::realmRoles);
        return convert;
    }

    static Collection<GrantedAuthority> realmRoles(Jwt jwt) {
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
