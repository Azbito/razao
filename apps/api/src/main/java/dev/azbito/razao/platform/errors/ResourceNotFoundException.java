package dev.azbito.razao.platform.errors;

/**
 * Recurso inexistente ou de outro escritório. Com o RLS, os dois casos são indistinguíveis,
 * e isso é proposital: a API nunca confirma que um ID de outro escritório existe.
 */
public class ResourceNotFoundException extends ApplicationException {

    private static final long serialVersionUID = 1L;

    /** Identificadores vão como texto: o MessageFormat não deve formatar UUID nem número. */
    public ResourceNotFoundException(ErrorCode code, Object... ids) {
        super(code, java.util.Arrays.stream(ids).map(String::valueOf).toArray());
    }
}
