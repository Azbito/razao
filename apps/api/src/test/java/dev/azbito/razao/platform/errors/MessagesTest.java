package dev.azbito.razao.platform.errors;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Garante que nenhum código de erro fica sem tradução, que os idiomas não divergem e que docs/erros.md
 * acompanha o código. Para regravar o documento: {@code ./mvnw test -Dtest=MessagesTest -Derrors.update=true}.
 */
class MessagesTest {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)}");

    private static final Path DOCUMENT = Path.of("../../docs/erros.md");
    private static final String GENERATED = "<!-- gerado por MessagesTest a partir daqui -->";
    private static final Map<String, String> SECTIONS = Map.ofEntries(
        Map.entry("GER", "Geral"), Map.entry("AUT", "Autenticação"), Map.entry("EMP", "Empresas"), Map.entry("FIS", "Fiscal"),
        Map.entry("CTB", "Contabilidade"), Map.entry("APU", "Apuração"), Map.entry("ARM", "Armazenamento de imagens"),
        Map.entry("EMI", "Emissão de NF-e"), Map.entry("NFS", "Emissão de NFS-e"), Map.entry("REC", "Receita Federal"), Map.entry("EQP", "Equipe"));

    private static Properties load(String file) throws IOException {
        var p = new Properties();
        try (var in = MessagesTest.class.getResourceAsStream("/i18n/" + file)) {
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return p;
    }

    @ParameterizedTest
    @ValueSource(strings = {"messages.properties", "messages_en.properties", "messages_es.properties"})
    void everyCodeHasMessagesWithTheSamePlaceholders(String file) throws IOException {
        Properties pt = load("messages.properties");
        Properties language = load(file);

        for (ErrorCode code : ErrorCode.values()) {
            String text = language.getProperty(code.key());
            assertThat(text).as("%s em %s", code.code(), file).isNotBlank();
            assertThat(placeholders(text)).as("marcadores de %s em %s", code.code(), file)
                .isEqualTo(placeholders(pt.getProperty(code.key())));
            new MessageFormat(text).format(new Object[] {"a", "b"}); // sintaxe válida
            assertThat(language.getProperty("error.title." + code.status().value()))
                .as("título do status %s em %s", code.status().value(), file).isNotBlank();
        }
        assertThat(language.stringPropertyNames()).isEqualTo(pt.stringPropertyNames());
    }

    @Test
    void codesAreUniqueAndWellFormed() {
        Set<String> seen = new TreeSet<>();
        for (ErrorCode c : ErrorCode.values()) {
            assertThat(c.code()).matches("[A-Z]{3}-\\d{3}");
            assertThat(seen.add(c.code())).as("código repetido: %s", c.code()).isTrue();
        }
    }

    @Test
    void theDocumentListsEveryCode() throws IOException {
        Properties pt = load("messages.properties");
        Properties en = load("messages_en.properties");
        var expected = new StringBuilder(GENERATED).append('\n');
        String section = "";
        for (ErrorCode code : ErrorCode.values()) {
            String prefix = code.code().substring(0, 3);
            if (!prefix.equals(section)) {
                section = prefix;
                assertThat(SECTIONS).as("seção de %s", prefix).containsKey(prefix);
                expected.append("\n## ").append(SECTIONS.get(prefix))
                    .append("\n\n| Código | HTTP | Mensagem (pt-BR) | Message (en) |\n|---|---|---|---|\n");
            }
            expected.append("| `%s` | %d | %s | %s |%n".formatted(code.code(), code.status().value(),
                plain(pt.getProperty(code.key())), plain(en.getProperty(code.key()))).replace("\r\n", "\n"));
        }
        String document = Files.readString(DOCUMENT).replace("\r\n", "\n");
        String intro = document.substring(0, document.indexOf(GENERATED));
        if (Boolean.getBoolean("errors.update")) {
            Files.writeString(DOCUMENT, intro + expected);
            return;
        }
        assertThat(document).as("docs/erros.md desatualizado: rode com -Derrors.update=true").isEqualTo(intro + expected);
    }

    /** No arquivo de mensagens o apóstrofo vem dobrado, porque quem lê é o MessageFormat. */
    private static String plain(String message) {
        return message.replace("''", "'").replace("|", "\\|");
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
    void choosesLanguageFromTheHeader(String header, String expected) {
        assertThat(Messages.choose(header)).isEqualTo(Locale.forLanguageTag(expected));
    }

    private static Set<String> placeholders(String text) {
        var s = new TreeSet<String>();
        var m = PLACEHOLDER.matcher(text);
        while (m.find()) {
            s.add(m.group(1));
        }
        return s;
    }
}
