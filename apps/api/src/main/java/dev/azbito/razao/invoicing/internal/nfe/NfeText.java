package dev.azbito.razao.invoicing.internal.nfe;

/**
 * Texto como o leiaute da NF-e aceita: só caracteres do Latin-1, sem espaço nas pontas nem repetido.
 * Fora disso a SEFAZ recusa a nota inteira por falha de schema.
 */
public final class NfeText {

    private NfeText() {
    }

    public static String clean(String text, int max) {
        if (text == null) {
            return null;
        }
        var out = new StringBuilder();
        text.codePoints().forEach(c -> {
            switch (c) {
                case '\u2013', '\u2014', '\u2212' -> out.append('-');
                case '\u2018', '\u2019' -> out.append('\'');
                case '\u201C', '\u201D' -> out.append('"');
                case '\u2022' -> out.append('*');
                case '\u2026' -> out.append("...");
                case '\u20AC' -> out.append("EUR");
                default -> {
                    if (Character.isWhitespace(c) || c == 0xA0) {
                        out.append(' ');
                    } else if (c >= 0x21 && c <= 0xFF && !(c >= 0x7F && c <= 0x9F)) {
                        out.appendCodePoint(c);
                    }
                }
            }
        });
        String clean = out.toString().replaceAll(" {2,}", " ").strip();
        return clean.length() <= max ? clean : clean.substring(0, max).strip();
    }
}
