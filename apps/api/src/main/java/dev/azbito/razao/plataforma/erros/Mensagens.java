package dev.azbito.razao.plataforma.erros;

import java.util.List;
import java.util.Locale;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;

/** Textos traduzidos da API (i18n/mensagens*.properties) e escolha do idioma pelo Accept-Language. */
@Component
public class Mensagens {

    public static final Locale PADRAO = Locale.forLanguageTag("pt-BR");
    public static final List<Locale> SUPORTADOS = List.of(PADRAO, Locale.ENGLISH, Locale.forLanguageTag("es"));

    private final MessageSource mensagens;

    public Mensagens(MessageSource mensagens) {
        this.mensagens = mensagens;
    }

    public String texto(CodigoErro codigo, Locale idioma, Object... argumentos) {
        return mensagens.getMessage(codigo.chave(), argumentos, codigo.codigo(), idioma);
    }

    public String titulo(HttpStatusCode status, Locale idioma) {
        return mensagens.getMessage("erro.titulo." + status.value(), null, String.valueOf(status.value()), idioma);
    }

    /** Modelo da mensagem, com os marcadores {0}, {1}... sem preencher (para o catálogo). */
    public String modelo(CodigoErro codigo, Locale idioma) {
        return mensagens.getMessage(codigo.chave(), null, codigo.codigo(), idioma);
    }

    /**
     * Primeiro idioma suportado na ordem de preferência do cliente, comparando só a língua
     * ({@code en-US} → inglês, {@code pt-PT} → português). Sem correspondência: português.
     */
    public static Locale escolher(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return PADRAO;
        }
        try {
            for (var faixa : Locale.LanguageRange.parse(acceptLanguage)) {
                String lingua = faixa.getRange().split("-")[0];
                for (Locale suportado : SUPORTADOS) {
                    if (suportado.getLanguage().equalsIgnoreCase(lingua)) {
                        return suportado;
                    }
                }
            }
        } catch (IllegalArgumentException headerMalFormado) {
            return PADRAO;
        }
        return PADRAO;
    }

    public static Locale escolher(HttpServletRequest request) {
        return escolher(request.getHeader("Accept-Language"));
    }
}
