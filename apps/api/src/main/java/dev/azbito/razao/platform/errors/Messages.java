package dev.azbito.razao.platform.errors;

import java.util.List;
import java.util.Locale;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;

/** Textos traduzidos da API (i18n/messages*.properties) e escolha do idioma pelo Accept-Language. */
@Component
public class Messages {

    public static final Locale DEFAULT = Locale.forLanguageTag("pt-BR");
    public static final List<Locale> SUPPORTED = List.of(DEFAULT, Locale.ENGLISH, Locale.forLanguageTag("es"));

    private final MessageSource messages;

    public Messages(MessageSource messages) {
        this.messages = messages;
    }

    public String text(ErrorCode code, Locale language, Object... arguments) {
        return messages.getMessage(code.key(), arguments, code.code(), language);
    }

    /** Mensagem de validação, pela chave ({@code validation.*}). */
    public String text(String key, Locale language) {
        return messages.getMessage(key, null, key, language);
    }

    public String title(HttpStatusCode status, Locale language) {
        return messages.getMessage("error.title." + status.value(), null, String.valueOf(status.value()), language);
    }

    /** Modelo da mensagem, com os marcadores {0}, {1}... sem preencher (para o catálogo). */
    public String template(ErrorCode code, Locale language) {
        return messages.getMessage(code.key(), null, code.code(), language);
    }

    /**
     * Primeiro idioma suportado na ordem de preferência do cliente, comparando só a língua
     * ({@code en-US} → inglês, {@code pt-PT} → português). Sem correspondência: português.
     */
    public static Locale choose(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return DEFAULT;
        }
        try {
            for (var range : Locale.LanguageRange.parse(acceptLanguage)) {
                String language = range.getRange().split("-")[0];
                for (Locale supported : SUPPORTED) {
                    if (supported.getLanguage().equalsIgnoreCase(language)) {
                        return supported;
                    }
                }
            }
        } catch (IllegalArgumentException malformedHeader) {
            return DEFAULT;
        }
        return DEFAULT;
    }

    public static Locale choose(HttpServletRequest request) {
        return choose(request.getHeader("Accept-Language"));
    }
}
