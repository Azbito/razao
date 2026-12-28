package dev.azbito.razao.platform.tenancy;

import java.io.IOException;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ProblemWriter;

/**
 * Lê o claim {@code tenant_id} do JWT (Keycloak) e liga o tenant pelo resto da requisição.
 * Usuário autenticado sem escritório recebe 403 com código AUT-003.
 * <p>
 * Não é um bean de propósito: se fosse, o Spring Boot também o registraria como filtro do
 * servlet, fora da cadeia do Spring Security.
 */
public class TenantFilter extends OncePerRequestFilter {

    public static final String TENANT_CLAIM = "tenant_id";

    /** Tamanho de {@code audit_log.user_name}. */
    private static final int MAX_NAME = 120;
    /** Tamanho de {@code office_member.email}. */
    private static final int MAX_EMAIL = 254;
    /** Papel do Keycloak que administra o escritório mesmo sem nada cadastrado aqui. */
    private static final String ADMIN_ROLE = "ROLE_ADMIN";

    private final ProblemWriter problems;

    public TenantFilter(ProblemWriter problems) {
        this.problems = problems;
    }

    private static TenantContext.Actor actor(Jwt token, boolean officeAdmin) {
        String name = Stream.of("name", "preferred_username", "email")
            .map(token::getClaimAsString)
            .filter(v -> v != null && !v.isBlank())
            .findFirst()
            .orElse(token.getSubject());
        name = name == null ? "desconhecido" : name.strip();
        String email = token.getClaimAsString("email");
        return TenantContext.Actor.user(Objects.requireNonNullElse(token.getSubject(), ""),
            name.substring(0, Math.min(name.length(), MAX_NAME)),
            email == null || email.length() > MAX_EMAIL ? null : email, officeAdmin);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth instanceof JwtAuthenticationToken jwt)) {
            chain.doFilter(request, response);
            return;
        }

        UUID tenant;
        try {
            tenant = UUID.fromString(jwt.getToken().getClaimAsString(TENANT_CLAIM));
        } catch (RuntimeException e) {
            problems.write(request, response, ErrorCode.AUT_003);
            return;
        }

        boolean officeAdmin = jwt.getAuthorities().stream().anyMatch(a -> ADMIN_ROLE.equals(a.getAuthority()));
        try {
            TenantContext.call(tenant, actor(jwt.getToken(), officeAdmin), () -> {
                chain.doFilter(request, response);
                return null;
            });
        } catch (IOException | ServletException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new ServletException(e);
        }
    }
}
