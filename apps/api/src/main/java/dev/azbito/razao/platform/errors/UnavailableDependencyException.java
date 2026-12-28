package dev.azbito.razao.platform.errors;

import java.util.List;

/** Serviço externo fora do ar depois das retentativas (calculadora, bucket). Normalmente 503. */
public class UnavailableDependencyException extends ApplicationException {

    private static final long serialVersionUID = 1L;

    public UnavailableDependencyException(ErrorCode code, Throwable cause) {
        super(code, List.of(), cause);
    }
}
