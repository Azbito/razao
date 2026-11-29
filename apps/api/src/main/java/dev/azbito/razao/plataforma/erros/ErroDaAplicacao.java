package dev.azbito.razao.plataforma.erros;

import java.util.Arrays;
import java.util.List;

/**
 * Erro esperado da aplicação: carrega o {@link CodigoErro} e os argumentos da mensagem, não o
 * texto. O texto é montado no idioma do cliente, só na hora de responder.
 * {@code getMessage()} serve para log e fica sempre igual, independente do idioma.
 */
public class ErroDaAplicacao extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final CodigoErro codigo;
    private final transient Object[] argumentos;
    private final transient List<?> detalhes;

    public ErroDaAplicacao(CodigoErro codigo, Object... argumentos) {
        this(codigo, List.of(), null, argumentos);
    }

    protected ErroDaAplicacao(CodigoErro codigo, List<?> detalhes, Throwable causa, Object... argumentos) {
        super(codigo.codigo() + (argumentos.length == 0 ? "" : " " + Arrays.toString(argumentos)), causa);
        this.codigo = codigo;
        this.argumentos = argumentos.clone();
        this.detalhes = List.copyOf(detalhes);
    }

    public CodigoErro codigo() {
        return codigo;
    }

    public Object[] argumentos() {
        return argumentos.clone();
    }

    /** Informação estruturada extra (ex.: erros por item vindos da calculadora da Receita). */
    public List<?> detalhes() {
        return detalhes;
    }
}
