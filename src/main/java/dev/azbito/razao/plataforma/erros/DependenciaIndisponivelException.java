package dev.azbito.razao.plataforma.erros;

import java.util.List;

/** Serviço externo fora do ar depois das retentativas (calculadora, bucket). Normalmente 503. */
public class DependenciaIndisponivelException extends ErroDaAplicacao {

    private static final long serialVersionUID = 1L;

    public DependenciaIndisponivelException(CodigoErro codigo, Throwable causa) {
        super(codigo, List.of(), causa);
    }
}
