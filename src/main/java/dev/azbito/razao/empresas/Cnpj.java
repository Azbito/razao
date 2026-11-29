package dev.azbito.razao.empresas;

import java.util.regex.Pattern;

/**
 * CNPJ validado, já no formato alfanumérico (IN RFB 2.229/2024, em vigor desde julho de 2026).
 * <p>
 * As 12 primeiras posições aceitam {@code 0-9} e {@code A-Z}; os 2 dígitos verificadores
 * continuam numéricos. O cálculo do DV é o mesmo módulo 11 de sempre, mas o valor de cada
 * caractere é {@code código ASCII - 48}. Para CNPJs só numéricos o resultado é idêntico ao antigo.
 */
public record Cnpj(String valor) {

    private static final Pattern FORMATO = Pattern.compile("[0-9A-Z]{12}[0-9]{2}");
    private static final int[] PESOS_DV1 = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
    private static final int[] PESOS_DV2 = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};

    public Cnpj {
        if (valor == null) {
            throw new IllegalArgumentException("CNPJ obrigatório");
        }
        valor = normalizar(valor);
        if (!FORMATO.matcher(valor).matches() || valor.chars().distinct().count() == 1) {
            throw new IllegalArgumentException("CNPJ com formato inválido");
        }
        if (dv(valor, PESOS_DV1) != valor.charAt(12) - '0' || dv(valor, PESOS_DV2) != valor.charAt(13) - '0') {
            throw new IllegalArgumentException("CNPJ com dígito verificador inválido");
        }
    }

    public static Cnpj de(String valor) {
        return new Cnpj(valor);
    }

    static String normalizar(String valor) {
        return valor.replaceAll("[./\\-\\s]", "").toUpperCase();
    }

    private static int dv(String cnpj, int[] pesos) {
        int soma = 0;
        for (int i = 0; i < pesos.length; i++) {
            soma += (cnpj.charAt(i) - 48) * pesos[i];
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }

    public String formatado() {
        return "%s.%s.%s/%s-%s".formatted(
            valor.substring(0, 2), valor.substring(2, 5), valor.substring(5, 8),
            valor.substring(8, 12), valor.substring(12));
    }

    @Override
    public String toString() {
        return valor;
    }
}
