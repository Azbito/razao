package dev.azbito.razao.companies;

import java.util.regex.Pattern;

/**
 * CNPJ validado, já no formato alfanumérico (IN RFB 2.229/2024, em vigor desde julho de 2026).
 * <p>
 * As 12 primeiras posições aceitam {@code 0-9} e {@code A-Z}; os 2 dígitos verificadores
 * continuam numéricos. O cálculo do DV é o mesmo módulo 11 de sempre, mas o valor de cada
 * caractere é {@code código ASCII - 48}. Para CNPJs só numéricos o resultado é idêntico ao antigo.
 */
public record CompanyTaxId(String value) {

    private static final Pattern FORMAT = Pattern.compile("[0-9A-Z]{12}[0-9]{2}");
    private static final int[] FIRST_DIGIT_WEIGHTS = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
    private static final int[] SECOND_DIGIT_WEIGHTS = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};

    public CompanyTaxId {
        if (value == null) {
            throw new IllegalArgumentException("CNPJ obrigatório");
        }
        value = normalize(value);
        if (!FORMAT.matcher(value).matches() || value.chars().distinct().count() == 1) {
            throw new IllegalArgumentException("CNPJ com formato inválido");
        }
        if (checkDigit(value, FIRST_DIGIT_WEIGHTS) != value.charAt(12) - '0' || checkDigit(value, SECOND_DIGIT_WEIGHTS) != value.charAt(13) - '0') {
            throw new IllegalArgumentException("CNPJ com dígito verificador inválido");
        }
    }

    public static CompanyTaxId of(String value) {
        return new CompanyTaxId(value);
    }

    static String normalize(String value) {
        return value.replaceAll("[./\\-\\s]", "").toUpperCase();
    }

    private static int checkDigit(String taxId, int[] weights) {
        int sum = 0;
        for (int i = 0; i < weights.length; i++) {
            sum += (taxId.charAt(i) - 48) * weights[i];
        }
        int remainder = sum % 11;
        return remainder < 2 ? 0 : 11 - remainder;
    }

    public String formatted() {
        return "%s.%s.%s/%s-%s".formatted(
            value.substring(0, 2), value.substring(2, 5), value.substring(5, 8),
            value.substring(8, 12), value.substring(12));
    }

    @Override
    public String toString() {
        return value;
    }
}
