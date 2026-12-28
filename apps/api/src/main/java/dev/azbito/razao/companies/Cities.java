package dev.azbito.razao.companies;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Municípios e códigos do IBGE, da lista pública de localidades (consulta de dezembro de 2026). Serve para
 * mostrar o nome e procurar; quem diz se o código vale para o cálculo é o {@link CityDirectory}.
 */
public final class Cities {

    private static final String FILE = "cities.txt";
    private static final Map<Integer, City> BY_CODE = load();

    private Cities() {
    }

    public record City(int code, String name, String state) {

        /** "Campinas - SP" */
        public String label() {
            return name + " - " + state;
        }
    }

    public static Optional<City> find(int code) {
        return Optional.ofNullable(BY_CODE.get(code));
    }

    /** Pelo começo do nome primeiro, depois por qualquer parte dele; sem ligar para acento. Aceita o código. */
    public static List<City> search(String text, int limit) {
        String wanted = plain(text.strip());
        if (wanted.isEmpty()) {
            return List.of();
        }
        return BY_CODE.values().stream()
            .filter(c -> plain(c.label()).contains(wanted) || String.valueOf(c.code()).startsWith(wanted))
            .sorted(Comparator.comparing((City c) -> !plain(c.name()).startsWith(wanted)).thenComparing(c -> plain(c.name()))
                .thenComparing(City::state))
            .limit(limit).toList();
    }

    private static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase();
    }

    private static Map<Integer, City> load() {
        var stream = Objects.requireNonNull(Cities.class.getClassLoader().getResourceAsStream(FILE), FILE);
        try (var lines = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            return lines.lines().filter(line -> !line.isBlank()).map(line -> line.split(";", 2)).map(parts -> {
                int code = Integer.parseInt(parts[0]);
                return new City(code, parts[1], StateCode.at(code).orElseThrow());
            }).collect(Collectors.toUnmodifiableMap(City::code, Function.identity()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
