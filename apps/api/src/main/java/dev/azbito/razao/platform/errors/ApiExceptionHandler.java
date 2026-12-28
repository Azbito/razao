package dev.azbito.razao.platform.errors;

import java.net.URI;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.core.JacksonException;

/**
 * Toda resposta de erro sai em Problem Details (RFC 9457) com:
 * <ul>
 *   <li>{@code code}: código estável do catálogo ({@link ErrorCode}), que o cliente deve tratar;</li>
 *   <li>{@code title} e {@code detail}: no idioma do {@code Accept-Language} (pt-BR, en, es);</li>
 *   <li>{@code errors}: lista de campos inválidos, quando for erro de validação;</li>
 *   <li>{@code details}: dados extras, como os erros por item vindos da calculadora da Receita.</li>
 * </ul>
 */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    static final String TYPE_BASE = "https://razao.azbito.dev/erros/";

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private static final String INSUFFICIENT_PRIVILEGE = "42501";

    private final Messages messages;

    ApiExceptionHandler(Messages messages) {
        this.messages = messages;
    }

    @ExceptionHandler(ApplicationException.class)
    ResponseEntity<Object> applicationException(ApplicationException e) {
        if (e.code().status().is5xxServerError()) {
            log.warn("{}", e.getMessage(), e);
        }
        var pd = problem(e.code(), e.code().status(), e.arguments());
        if (!e.details().isEmpty()) {
            pd.setProperty("details", e.details());
        }
        if (e.field() != null) {
            pd.setProperty("errors", List.of(Map.of("field", e.field(), "message", Objects.requireNonNullElse(pd.getDetail(), ""))));
        }
        return respond(pd);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Object> conflict(DataIntegrityViolationException e) {
        return respond(problem(ErrorCode.GER_002, ErrorCode.GER_002.status()));
    }

    /** O RLS recusou a escrita: a função da pessoa não grava ali, mesmo que a rota tenha deixado passar. */
    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<Object> database(DataAccessException e) {
        if (e.getMostSpecificCause() instanceof SQLException sql && INSUFFICIENT_PRIVILEGE.equals(sql.getSQLState())) {
            log.warn("Banco recusou a escrita: {}", sql.getMessage());
            return respond(problem(ErrorCode.AUT_002, ErrorCode.AUT_002.status()));
        }
        return unexpected(e);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> unexpected(Exception e) {
        log.error("Erro inesperado", e);
        return respond(problem(ErrorCode.GER_999, ErrorCode.GER_999.status()));
    }

    /** 400 de Bean Validation: lista cada campo com a mensagem já no idioma do cliente. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex, HttpHeaders headers,
                                                                  HttpStatusCode status, WebRequest request) {
        var pd = problem(ErrorCode.GER_001, status);
        var errors = new ArrayList<Map<String, String>>();
        ex.getBindingResult().getFieldErrors().forEach(f -> errors.add(Map.of(
            "field", f.getField(),
            "message", Objects.requireNonNullElse(f.getDefaultMessage(), ""))));
        ex.getBindingResult().getGlobalErrors().forEach(g -> errors.add(Map.of(
            "field", g.getObjectName(),
            "message", Objects.requireNonNullElse(g.getDefaultMessage(), ""))));
        pd.setProperty("errors", errors);
        return handleExceptionInternal(ex, pd, headers, status, request);
    }

    /** O mesmo para parâmetro da URL fora do limite, como o tamanho da página. */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex, HttpHeaders headers,
                                                                            HttpStatusCode status, WebRequest request) {
        var pd = problem(ErrorCode.GER_001, status);
        pd.setProperty("errors", ex.getParameterValidationResults().stream()
            .flatMap(p -> p.getResolvableErrors().stream().map(e -> Map.of(
                "field", Objects.requireNonNullElse(p.getMethodParameter().getParameterName(), ""),
                "message", Objects.requireNonNullElse(e.getDefaultMessage(), ""))))
            .toList());
        return handleExceptionInternal(ex, pd, headers, status, request);
    }

    /** Demais erros do Spring MVC (405, 415, rota inexistente, parâmetro errado...): ganham código e tradução. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        if (!(body instanceof ProblemDetail pd) || pd.getProperties() == null || !pd.getProperties().containsKey("code")) {
            var problem = problem(frameworkCode(ex, statusCode), statusCode);
            failedField(ex).ifPresent(field -> problem.setProperty("errors",
                List.of(Map.of("field", field, "message", messages.text("validation.invalid-format", LocaleContextHolder.getLocale())))));
            body = problem;
        }
        // Cópia: os headers podem vir de uma exceção do Spring e ser somente leitura.
        HttpHeaders withLanguage = HttpHeaders.copyOf(headers);
        withLanguage.set(HttpHeaders.CONTENT_LANGUAGE, LocaleContextHolder.getLocale().toLanguageTag());
        return super.handleExceptionInternal(ex, body, withLanguage, statusCode, request);
    }

    /** Campo do JSON ou parâmetro que não pôde ser convertido (data, número ou opção inválida). */
    private static Optional<String> failedField(Exception ex) {
        if (ex instanceof MethodArgumentTypeMismatchException parameter) {
            return Optional.of(parameter.getName());
        }
        if (ex instanceof MissingServletRequestParameterException missing) {
            return Optional.of(missing.getParameterName());
        }
        if (!(ex.getCause() instanceof JacksonException json) || json.getPath().isEmpty()) {
            return Optional.empty();
        }
        var path = new StringBuilder();
        for (var part : json.getPath()) {
            if (part.getPropertyName() == null) {
                path.append('[').append(part.getIndex()).append(']');
            } else {
                path.append(path.isEmpty() ? "" : ".").append(part.getPropertyName());
            }
        }
        return Optional.of(path.toString());
    }

    private static ErrorCode frameworkCode(Exception ex, HttpStatusCode status) {
        return switch (ex) {
            case HttpMessageNotReadableException _ -> ErrorCode.GER_003;
            case MaxUploadSizeExceededException _ -> ErrorCode.GER_004;
            case HttpRequestMethodNotSupportedException _ -> ErrorCode.GER_005;
            case HttpMediaTypeNotSupportedException _ -> ErrorCode.GER_006;
            case NoResourceFoundException _ -> ErrorCode.GER_007;
            default -> status.is4xxClientError() ? ErrorCode.GER_008 : ErrorCode.GER_999;
        };
    }

    private ProblemDetail problem(ErrorCode code, HttpStatusCode status, Object... arguments) {
        Locale language = LocaleContextHolder.getLocale();
        var pd = ProblemDetail.forStatusAndDetail(status, messages.text(code, language, arguments));
        pd.setType(URI.create(TYPE_BASE + code.code()));
        pd.setTitle(messages.title(status, language));
        pd.setProperty("code", code.code());
        return pd;
    }

    private static ResponseEntity<Object> respond(ProblemDetail pd) {
        return ResponseEntity.status(pd.getStatus())
            .header(HttpHeaders.CONTENT_LANGUAGE, LocaleContextHolder.getLocale().toLanguageTag())
            .body(pd);
    }
}
