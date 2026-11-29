package dev.azbito.razao.plataforma.erros;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Toda resposta de erro sai em Problem Details (RFC 9457) com:
 * <ul>
 *   <li>{@code code}: código estável do catálogo ({@link CodigoErro}), que o cliente deve tratar;</li>
 *   <li>{@code title} e {@code detail}: no idioma do {@code Accept-Language} (pt-BR, en, es);</li>
 *   <li>{@code errors}: lista de campos inválidos, quando for erro de validação;</li>
 *   <li>{@code details}: dados extras, como os erros por item vindos da calculadora da Receita.</li>
 * </ul>
 */
@RestControllerAdvice
class TratadorDeErros extends ResponseEntityExceptionHandler {

    static final String TIPO_BASE = "https://razao.azbito.dev/erros/";

    private static final Logger log = LoggerFactory.getLogger(TratadorDeErros.class);

    private final Mensagens mensagens;

    TratadorDeErros(Mensagens mensagens) {
        this.mensagens = mensagens;
    }

    @ExceptionHandler(ErroDaAplicacao.class)
    ResponseEntity<Object> erroDaAplicacao(ErroDaAplicacao e) {
        if (e.codigo().status().is5xxServerError()) {
            log.warn("{}", e.getMessage(), e);
        }
        var pd = problema(e.codigo(), e.codigo().status(), e.argumentos());
        if (!e.detalhes().isEmpty()) {
            pd.setProperty("details", e.detalhes());
        }
        return responder(pd);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Object> conflito(DataIntegrityViolationException e) {
        return responder(problema(CodigoErro.GER_002, CodigoErro.GER_002.status()));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> inesperado(Exception e) {
        log.error("Erro inesperado", e);
        return responder(problema(CodigoErro.GER_999, CodigoErro.GER_999.status()));
    }

    /** 400 de Bean Validation: lista cada campo com a mensagem já no idioma do cliente. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex, HttpHeaders headers,
                                                                  HttpStatusCode status, WebRequest request) {
        var pd = problema(CodigoErro.GER_001, status);
        var erros = new ArrayList<Map<String, String>>();
        ex.getBindingResult().getFieldErrors().forEach(f -> erros.add(Map.of(
            "field", f.getField(),
            "message", Objects.requireNonNullElse(f.getDefaultMessage(), ""))));
        ex.getBindingResult().getGlobalErrors().forEach(g -> erros.add(Map.of(
            "field", g.getObjectName(),
            "message", Objects.requireNonNullElse(g.getDefaultMessage(), ""))));
        pd.setProperty("errors", erros);
        return handleExceptionInternal(ex, pd, headers, status, request);
    }

    /** Demais erros do Spring MVC (405, 415, rota inexistente, parâmetro errado...): ganham código e tradução. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        if (!(body instanceof ProblemDetail pd) || pd.getProperties() == null || !pd.getProperties().containsKey("code")) {
            body = problema(codigoDoFramework(ex, statusCode), statusCode);
        }
        // Cópia: os headers podem vir de uma exceção do Spring e ser somente leitura.
        HttpHeaders comIdioma = HttpHeaders.copyOf(headers);
        comIdioma.set(HttpHeaders.CONTENT_LANGUAGE, LocaleContextHolder.getLocale().toLanguageTag());
        return super.handleExceptionInternal(ex, body, comIdioma, statusCode, request);
    }

    private static CodigoErro codigoDoFramework(Exception ex, HttpStatusCode status) {
        return switch (ex) {
            case HttpMessageNotReadableException _ -> CodigoErro.GER_003;
            case MaxUploadSizeExceededException _ -> CodigoErro.GER_004;
            case HttpRequestMethodNotSupportedException _ -> CodigoErro.GER_005;
            case HttpMediaTypeNotSupportedException _ -> CodigoErro.GER_006;
            case NoResourceFoundException _ -> CodigoErro.GER_007;
            default -> status.is4xxClientError() ? CodigoErro.GER_008 : CodigoErro.GER_999;
        };
    }

    private ProblemDetail problema(CodigoErro codigo, HttpStatusCode status, Object... argumentos) {
        Locale idioma = LocaleContextHolder.getLocale();
        var pd = ProblemDetail.forStatusAndDetail(status, mensagens.texto(codigo, idioma, argumentos));
        pd.setType(URI.create(TIPO_BASE + codigo.codigo()));
        pd.setTitle(mensagens.titulo(status, idioma));
        pd.setProperty("code", codigo.codigo());
        return pd;
    }

    private static ResponseEntity<Object> responder(ProblemDetail pd) {
        return ResponseEntity.status(pd.getStatus())
            .header(HttpHeaders.CONTENT_LANGUAGE, LocaleContextHolder.getLocale().toLanguageTag())
            .body(pd);
    }

    /** Para o catálogo: evita expor mapas mutáveis. */
    static Map<String, Object> resumo(CodigoErro c, Mensagens m, Locale idioma) {
        var r = new LinkedHashMap<String, Object>();
        r.put("code", c.codigo());
        r.put("status", c.status().value());
        r.put("title", m.titulo(c.status(), idioma));
        r.put("message", m.modelo(c, idioma));
        return r;
    }
}
