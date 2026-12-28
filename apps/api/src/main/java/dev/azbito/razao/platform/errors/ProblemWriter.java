package dev.azbito.razao.platform.errors;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/**
 * Escreve Problem Details direto na resposta, para erros que acontecem nos filtros de segurança
 * (401/403), antes de a requisição chegar ao Spring MVC e ao {@link ApiExceptionHandler}.
 * Mesmo formato, mesmo código, mesmo idioma.
 */
@Component
public class ProblemWriter {

    private final Messages messages;
    private final JsonMapper json;

    public ProblemWriter(Messages messages, JsonMapper json) {
        this.messages = messages;
        this.json = json;
    }

    public void write(HttpServletRequest request, HttpServletResponse response, ErrorCode code) throws IOException {
        Locale language = Messages.choose(request);
        var body = new LinkedHashMap<String, Object>();
        body.put("type", ApiExceptionHandler.TYPE_BASE + code.code());
        body.put("title", messages.title(code.status(), language));
        body.put("status", code.status().value());
        body.put("detail", messages.text(code, language));
        body.put("instance", request.getRequestURI());
        body.put("code", code.code());

        response.setStatus(code.status().value());
        response.setContentType("application/problem+json");
        response.setCharacterEncoding("UTF-8");
        response.setHeader(HttpHeaders.CONTENT_LANGUAGE, language.toLanguageTag());
        json.writeValue(response.getOutputStream(), body);
    }
}
