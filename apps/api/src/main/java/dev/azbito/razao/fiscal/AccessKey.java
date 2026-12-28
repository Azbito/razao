package dev.azbito.razao.fiscal;

import java.time.YearMonth;
import java.util.regex.Pattern;

/**
 * Chave de acesso da NF-e: 44 posições.
 * <pre>
 * cUF(2) AAMM(4) CNPJ(14) mod(2) serie(3) nNF(9) tpEmis(1) cNF(8) cDV(1)
 * </pre>
 * O DV é módulo 11 com pesos 2..9 da direita para a esquerda. Com o CNPJ alfanumérico, o valor de
 * cada caractere é {@code ASCII - 48}, a mesma regra do DV do CNPJ (para dígitos, nada muda).
 */
public record AccessKey(String value) {

    private static final Pattern FORMAT = Pattern.compile("\\d{6}[0-9A-Z]{12}\\d{26}");

    public AccessKey {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("Chave de acesso com formato inválido: " + value);
        }
        int month = Integer.parseInt(value.substring(4, 6));
        if (month < 1 || month > 12) {
            throw new IllegalArgumentException("Chave de acesso com mês inválido: " + value);
        }
        if (checkDigit(value.substring(0, 43)) != value.charAt(43) - '0') {
            throw new IllegalArgumentException("Chave de acesso com dígito verificador inválido: " + value);
        }
    }

    public static AccessKey generate(int stateCode, YearMonth issuing, String taxId, int model, int series, int number,
                                      int issueMode, int randomCode) {
        String withoutCheckDigit = "%02d%02d%02d%s%02d%03d%09d%d%08d".formatted(
            stateCode, issuing.getYear() % 100, issuing.getMonthValue(), taxId, model, series, number, issueMode, randomCode);
        return new AccessKey(withoutCheckDigit + checkDigit(withoutCheckDigit));
    }

    public static int checkDigit(String withoutCheckDigit) {
        int sum = 0;
        int weight = 2;
        for (int i = withoutCheckDigit.length() - 1; i >= 0; i--) {
            sum += (withoutCheckDigit.charAt(i) - 48) * weight;
            weight = weight == 9 ? 2 : weight + 1;
        }
        int remainder = sum % 11;
        return remainder < 2 ? 0 : 11 - remainder;
    }

    /** CNPJ de quem emitiu ou, nas séries de pessoa física (920 a 969), o CPF. */
    public String issuer() {
        String field = value.substring(6, 20);
        int series = Integer.parseInt(value.substring(22, 25));
        return series >= 920 && series <= 969 && field.startsWith("000") ? field.substring(3) : field;
    }

    public YearMonth period() {
        return YearMonth.of(2000 + Integer.parseInt(value.substring(2, 4)), Integer.parseInt(value.substring(4, 6)));
    }

    public String model() {
        return value.substring(20, 22);
    }

    public String series() {
        return String.valueOf(Integer.parseInt(value.substring(22, 25)));
    }

    public String number() {
        return String.valueOf(Integer.parseInt(value.substring(25, 34)));
    }

    public int checkDigit() {
        return value.charAt(43) - '0';
    }

    public String id() {
        return "NFe" + value;
    }

    @Override
    public String toString() {
        return value;
    }
}
