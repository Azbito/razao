package dev.azbito.razao.plataforma.erros;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Catálogo público de códigos de erro, no idioma do Accept-Language. Serve para o frontend
 * montar as próprias mensagens e para a documentação. Os marcadores {0}, {1}... são preenchidos
 * na resposta de erro real.
 */
@RestController
class CatalogoDeErrosController {

    private final Mensagens mensagens;

    CatalogoDeErrosController(Mensagens mensagens) {
        this.mensagens = mensagens;
    }

    @GetMapping("/api/error-codes")
    List<Map<String, Object>> listar() {
        var idioma = LocaleContextHolder.getLocale();
        return Arrays.stream(CodigoErro.values())
            .map(c -> TratadorDeErros.resumo(c, mensagens, idioma))
            .toList();
    }
}
