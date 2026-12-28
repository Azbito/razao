package dev.azbito.razao.platform.errors;

import java.util.List;

/** Violação de regra de negócio. O status vem do código (normalmente 422). */
public class BusinessRuleException extends ApplicationException {

    private static final long serialVersionUID = 1L;

    public BusinessRuleException(ErrorCode code, Object... arguments) {
        super(code, arguments);
    }

    public BusinessRuleException(ErrorCode code, List<?> details, Object... arguments) {
        super(code, details, null, arguments);
    }
}
