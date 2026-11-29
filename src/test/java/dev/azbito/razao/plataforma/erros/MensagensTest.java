package dev.azbito.razao.plataforma.erros;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Garante que nenhum código de erro fica sem tradução e que os idiomas não divergem. */
class MensagensTest {

    private static final Pattern MARCADOR = Pattern.compile("\\{(\\d+)}");

    private static Properties carregar(String arquivo) throws IOException {
        var p = new Properties();
        try (var in = MensagensTest.class.getResourceAsStream("/i18n/" + arquivo)) {
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return p;
    }

    @ParameterizedTest
    @ValueSource(strings = {"mensagens.properties", "mensagens_en.properties", "mensagens_es.properties"})
    void todoCodigoTemMensagemComMarcadoresIguaisAoPortugues(String arquivo) throws IOException {
        Properties pt = carregar("mensagens.properties");
        Properties idioma = carregar(arquivo);

        for (CodigoErro codigo : CodigoErro.values()) {
            String texto = idioma.getProperty(codigo.chave());
            assertThat(texto).as("%s em %s", codigo.codigo(), arquivo).isNotBlank();
            assertThat(marcadores(texto)).as("marcadores de %s em %s", codigo.codigo(), arquivo)
                .isEqualTo(marcadores(pt.getProperty(codigo.chave())));
            new MessageFormat(texto).format(new Object[] {"a", "b"}); // sintaxe válida
            assertThat(idioma.getProperty("erro.titulo." + codigo.status().value()))
                .as("título do status %s em %s", codigo.status().value(), arquivo).isNotBlank();
        }
        assertThat(idioma.stringPropertyNames()).isEqualTo(pt.stringPropertyNames());
    }

    @Test
    void codigosSaoUnicosENoFormatoPrefixoNumero() {
        Set<String> vistos = new TreeSet<>();
        for (CodigoErro c : CodigoErro.values()) {
            assertThat(c.codigo()).matches("[A-Z]{3}-\\d{3}");
            assertThat(vistos.add(c.codigo())).as("código repetido: %s", c.codigo()).isTrue();
        }
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
        "null, pt-BR",
        "'en-US,en;q=0.9', en",
        "'fr-FR, es;q=0.8', es",
        "'pt-PT', pt-BR",
        "'de-DE', pt-BR",
        "'*', pt-BR",
        "'isso não é um header', pt-BR"})
    void escolheIdiomaPeloAcceptLanguage(String header, String esperado) {
        assertThat(Mensagens.escolher(header)).isEqualTo(Locale.forLanguageTag(esperado));
    }

    private static Set<String> marcadores(String texto) {
        var s = new TreeSet<String>();
        var m = MARCADOR.matcher(texto);
        while (m.find()) {
            s.add(m.group(1));
        }
        return s;
    }
}
