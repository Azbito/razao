package dev.azbito.razao.companies;

import java.util.Map;
import java.util.Optional;

/** Código do IBGE de cada UF: são os 2 primeiros dígitos do código do município e da chave de acesso. */
public final class StateCode {

    private static final Map<String, Integer> CODES = Map.ofEntries(
        Map.entry("RO", 11), Map.entry("AC", 12), Map.entry("AM", 13), Map.entry("RR", 14), Map.entry("PA", 15),
        Map.entry("AP", 16), Map.entry("TO", 17), Map.entry("MA", 21), Map.entry("PI", 22), Map.entry("CE", 23),
        Map.entry("RN", 24), Map.entry("PB", 25), Map.entry("PE", 26), Map.entry("AL", 27), Map.entry("SE", 28),
        Map.entry("BA", 29), Map.entry("MG", 31), Map.entry("ES", 32), Map.entry("RJ", 33), Map.entry("SP", 35),
        Map.entry("PR", 41), Map.entry("SC", 42), Map.entry("RS", 43), Map.entry("MS", 50), Map.entry("MT", 51),
        Map.entry("GO", 52), Map.entry("DF", 53));

    private StateCode() {
    }

    public static Optional<Integer> of(String state) {
        return Optional.ofNullable(CODES.get(state));
    }

    /** A UF do município. */
    public static Optional<String> at(int cityCode) {
        return CODES.entrySet().stream().filter(e -> e.getValue() == cityCode / 100_000).map(Map.Entry::getKey).findFirst();
    }

    /** O município é desta UF? Confere só o prefixo do código. */
    public static boolean matches(String state, int cityCode) {
        return of(state).filter(code -> code == cityCode / 100_000).isPresent();
    }
}
