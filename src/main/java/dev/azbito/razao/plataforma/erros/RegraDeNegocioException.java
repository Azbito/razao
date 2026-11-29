package dev.azbito.razao.plataforma.erros;

import java.util.List;

/** Violação de regra de negócio. O status vem do código (normalmente 422). */
public class RegraDeNegocioException extends ErroDaAplicacao {

    private static final long serialVersionUID = 1L;

    public RegraDeNegocioException(CodigoErro codigo, Object... argumentos) {
        super(codigo, argumentos);
    }

    public RegraDeNegocioException(CodigoErro codigo, List<?> detalhes, Object... argumentos) {
        super(codigo, detalhes, null, argumentos);
    }
}
