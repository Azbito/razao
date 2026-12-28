package dev.azbito.razao.platform.errors;

import dev.azbito.razao.platform.access.OpenToAuthenticated;
import java.util.Arrays;
import java.util.List;

import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Catálogo público de códigos de erro, no idioma do Accept-Language. Serve para o frontend
 * montar as próprias mensagens e para a documentação. Os marcadores {0}, {1}... são preenchidos
 * na resposta de erro real.
 */
@Tag(name = "Erros", description = "Catálogo de códigos de erro")
@RestController
class ErrorCatalogController {

    record Entry(String code, int status, String title, String message) {
    }

    private final Messages messages;

    ErrorCatalogController(Messages messages) {
        this.messages = messages;
    }

    @Operation(summary = "Todos os códigos, no idioma pedido")
    @OpenToAuthenticated
    @GetMapping("/api/error-codes")
    List<Entry> list() {
        var language = LocaleContextHolder.getLocale();
        return Arrays.stream(ErrorCode.values())
            .map(c -> new Entry(c.code(), c.status().value(), messages.title(c.status(), language), messages.template(c, language)))
            .toList();
    }
}
