package dev.azbito.razao.plataforma.tenancy;

import java.io.IOException;
import java.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.EscritorDeProblema;

/**
 * Lê o claim {@code escritorio_id} do JWT (Keycloak) e liga o tenant pelo resto da requisição.
 * Usuário autenticado sem escritório recebe 403 com código AUT-003.
 * <p>
 * Não é um bean de propósito: se fosse, o Spring Boot também o registraria como filtro do
 * servlet, fora da cadeia do Spring Security.
 */
public class TenantFilter extends OncePerRequestFilter {

    public static final String CLAIM_ESCRITORIO = "escritorio_id";

    private final EscritorDeProblema problemas;

    public TenantFilter(EscritorDeProblema problemas) {
        this.problemas = problemas;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth instanceof JwtAuthenticationToken jwt)) {
            chain.doFilter(request, response);
            return;
        }

        UUID escritorio;
        try {
            escritorio = UUID.fromString(jwt.getToken().getClaimAsString(CLAIM_ESCRITORIO));
        } catch (RuntimeException e) {
            problemas.escrever(request, response, CodigoErro.AUT_003);
            return;
        }

        try {
            TenantContext.chamar(escritorio, () -> {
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
