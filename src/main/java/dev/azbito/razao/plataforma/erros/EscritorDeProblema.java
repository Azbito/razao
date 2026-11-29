package dev.azbito.razao.plataforma.erros;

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
 * (401/403), antes de a requisição chegar ao Spring MVC e ao {@link TratadorDeErros}.
 * Mesmo formato, mesmo código, mesmo idioma.
 */
@Component
public class EscritorDeProblema {

    private final Mensagens mensagens;
    private final JsonMapper json;

    public EscritorDeProblema(Mensagens mensagens, JsonMapper json) {
        this.mensagens = mensagens;
        this.json = json;
    }

    public void escrever(HttpServletRequest request, HttpServletResponse response, CodigoErro codigo) throws IOException {
        Locale idioma = Mensagens.escolher(request);
        var corpo = new LinkedHashMap<String, Object>();
        corpo.put("type", TratadorDeErros.TIPO_BASE + codigo.codigo());
        corpo.put("title", mensagens.titulo(codigo.status(), idioma));
        corpo.put("status", codigo.status().value());
        corpo.put("detail", mensagens.texto(codigo, idioma));
        corpo.put("instance", request.getRequestURI());
        corpo.put("code", codigo.codigo());

        response.setStatus(codigo.status().value());
        response.setContentType("application/problem+json");
        response.setCharacterEncoding("UTF-8");
        response.setHeader(HttpHeaders.CONTENT_LANGUAGE, idioma.toLanguageTag());
        json.writeValue(response.getOutputStream(), corpo);
    }
}
