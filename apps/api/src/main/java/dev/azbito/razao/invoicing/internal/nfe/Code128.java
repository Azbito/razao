package dev.azbito.razao.invoicing.internal.nfe;

import java.util.ArrayList;
import java.util.List;

/**
 * Código de barras da chave de acesso no DANFE (CODE-128). Números vão aos pares no conjunto C, que é
 * o que o manual pede; as letras do CNPJ alfanumérico só existem no conjunto B.
 */
final class Code128 {

    private static final String[] PATTERNS = ("212222 222122 222221 121223 121322 131222 122213 122312 132212 221213 221312 231212 "
        + "112232 122132 122231 113222 123122 123221 223211 221132 221231 213212 223112 312131 311222 321122 321221 312212 322112 "
        + "322211 212123 212321 232121 111323 131123 131321 112313 132113 132311 211313 231113 231311 112133 112331 132131 113123 "
        + "113321 133121 313121 211331 231131 213113 213311 213131 311123 311321 331121 312113 312311 332111 314111 221411 431111 "
        + "111224 111422 121124 121421 141122 141221 112214 112412 122114 122411 142112 142211 241211 221114 413111 241112 134111 "
        + "111242 121142 121241 114212 124112 124211 411212 421112 421211 212141 214121 412121 111143 111341 131141 114113 114311 "
        + "411113 411311 113141 114131 311141 411131 211412 211214 211232 2331112").split(" ");
    private static final int TO_C = 99;
    private static final int TO_B = 100;
    private static final int START_C = 105;
    private static final int STOP = 106;

    private Code128() {
    }

    /** Larguras alternadas de barra e espaço, começando por barra. */
    static int[] widths(String key) {
        List<Integer> symbols = symbols(key);
        int check = symbols.getFirst();
        for (int i = 1; i < symbols.size(); i++) {
            check += i * symbols.get(i);
        }
        symbols.add(check % 103);
        symbols.add(STOP);
        return symbols.stream().flatMapToInt(s -> PATTERNS[s].chars().map(c -> c - '0')).toArray();
    }

    private static List<Integer> symbols(String key) {
        var symbols = new ArrayList<Integer>();
        symbols.add(START_C);
        if (key.chars().allMatch(Character::isDigit)) {
            pairs(symbols, key);
            return symbols;
        }
        // UF, ano e mês | CNPJ com letras | o resto, só números.
        pairs(symbols, key.substring(0, 6));
        symbols.add(TO_B);
        key.substring(6, 20).chars().forEach(c -> symbols.add(c - ' '));
        symbols.add(TO_C);
        pairs(symbols, key.substring(20));
        return symbols;
    }

    private static void pairs(List<Integer> symbols, String digits) {
        for (int i = 0; i < digits.length(); i += 2) {
            symbols.add(Integer.parseInt(digits.substring(i, i + 2)));
        }
    }
}
