package dev.azbito.razao.platform.errors;

import java.util.Arrays;
import java.util.List;

/**
 * Erro esperado da aplicação: carrega o {@link ErrorCode} e os argumentos da mensagem, não o
 * texto. O texto é montado no idioma do cliente, só na hora de responder.
 * {@code getMessage()} serve para log e fica sempre igual, independente do idioma.
 */
public class ApplicationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final ErrorCode code;
    private final transient Object[] arguments;
    private final transient List<?> details;
    private String field;

    public ApplicationException(ErrorCode code, Object... arguments) {
        this(code, List.of(), null, arguments);
    }

    protected ApplicationException(ErrorCode code, List<?> details, Throwable cause, Object... arguments) {
        super(code.code() + (arguments.length == 0 ? "" : " " + Arrays.toString(arguments)), cause);
        this.code = code;
        this.arguments = arguments.clone();
        this.details = List.copyOf(details);
    }

    /** Campo do pedido que causou o erro, no mesmo formato do Bean Validation ({@code items[0].commodityCode}). */
    public ApplicationException at(String field) {
        this.field = field;
        return this;
    }

    public String field() {
        return field;
    }

    public ErrorCode code() {
        return code;
    }

    public Object[] arguments() {
        return arguments.clone();
    }

    /** Informação estruturada extra (ex.: erros por item vindos da calculadora da Receita). */
    public List<?> details() {
        return details;
    }
}
