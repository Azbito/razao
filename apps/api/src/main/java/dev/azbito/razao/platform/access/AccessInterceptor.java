package dev.azbito.razao.platform.access;

import java.lang.annotation.Annotation;
import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import dev.azbito.razao.platform.errors.ApplicationException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;
import dev.azbito.razao.platform.tenancy.TenantContext;

import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Confere a permissão antes de chegar ao controlador. Rota de {@code /api} sem nenhuma das anotações
 * é recusada: esquecer de anotar não abre nada.
 */
class AccessInterceptor implements HandlerInterceptor {

    private final AccessStore store;

    AccessInterceptor(AccessStore store) {
        this.store = store;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method) || method.hasMethodAnnotation(OpenToAuthenticated.class)) {
            return true;
        }
        if (TenantContext.current().isEmpty()) {
            throw denied(ErrorCode.AUT_002);
        }
        var access = store.current();
        if (!access.member()) {
            throw denied(ErrorCode.AUT_004);
        }
        if (!allowed(access, method, request)) {
            throw denied(ErrorCode.AUT_002);
        }
        requireVisibleCompany(request);
        return true;
    }

    private static boolean allowed(Access access, HandlerMethod method, HttpServletRequest request) {
        if (find(method, RequiresAdministrator.class) != null) {
            return access.administrator();
        }
        boolean reading = HttpMethod.GET.matches(request.getMethod()) || HttpMethod.HEAD.matches(request.getMethod());
        if (method.hasMethodAnnotation(RequiresMember.class)) {
            return reading;
        }
        var required = find(method, RequiresArea.class);
        return required != null && access.allows(required.value(), reading ? Level.READ : Level.WRITE);
    }

    /** A anotação do método vale mais que a da classe. */
    private static <A extends Annotation> A find(HandlerMethod method, Class<A> type) {
        A onMethod = method.getMethodAnnotation(type);
        return onMethod != null ? onMethod : AnnotatedElementUtils.findMergedAnnotation(method.getBeanType(), type);
    }

    private void requireVisibleCompany(HttpServletRequest request) {
        if (!(request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> variables)
            || !(variables.get("companyId") instanceof String value)) {
            return;
        }
        UUID id;
        try {
            id = UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return; // o controlador responde o erro de parâmetro
        }
        if (!store.sees(id)) {
            throw new ResourceNotFoundException(ErrorCode.EMP_001, id);
        }
    }

    private static ApplicationException denied(ErrorCode code) {
        return new ApplicationException(code);
    }
}
