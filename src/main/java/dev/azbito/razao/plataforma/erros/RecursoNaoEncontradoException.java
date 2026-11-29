package dev.azbito.razao.plataforma.erros;

/**
 * Recurso inexistente ou de outro escritório. Com o RLS, os dois casos são indistinguíveis,
 * e isso é proposital: a API nunca confirma que um ID de outro escritório existe.
 */
public class RecursoNaoEncontradoException extends ErroDaAplicacao {

    private static final long serialVersionUID = 1L;

    /** Identificadores vão como texto: o MessageFormat não deve formatar UUID nem número. */
    public RecursoNaoEncontradoException(CodigoErro codigo, Object... ids) {
        super(codigo, java.util.Arrays.stream(ids).map(String::valueOf).toArray());
    }
}
