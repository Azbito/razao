package dev.azbito.razao.plataforma.erros;

import java.util.Locale;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;

@Configuration(proxyBeanMethods = false)
class I18nConfig {

    /**
     * Mesmo critério de idioma no MVC e nos filtros de segurança (que rodam antes do
     * DispatcherServlet). Também é o idioma das mensagens do Bean Validation.
     */
    @Bean
    LocaleResolver localeResolver() {
        return new LocaleResolver() {
            @Override
            public Locale resolveLocale(HttpServletRequest request) {
                return Mensagens.escolher(request);
            }

            @Override
            public void setLocale(HttpServletRequest request, HttpServletResponse response, Locale locale) {
                throw new UnsupportedOperationException("Idioma vem só do Accept-Language");
            }
        };
    }
}
