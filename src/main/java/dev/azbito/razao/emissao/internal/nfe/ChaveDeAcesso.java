package dev.azbito.razao.emissao.internal.nfe;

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
public record ChaveDeAcesso(String valor) {

    private static final Pattern FORMATO = Pattern.compile("\\d{6}[0-9A-Z]{12}\\d{26}");

    public ChaveDeAcesso {
        if (valor == null || !FORMATO.matcher(valor).matches()) {
            throw new IllegalArgumentException("Chave de acesso com formato inválido: " + valor);
        }
        if (dv(valor.substring(0, 43)) != valor.charAt(43) - '0') {
            throw new IllegalArgumentException("Chave de acesso com dígito verificador inválido: " + valor);
        }
    }

    public static ChaveDeAcesso gerar(int cUF, YearMonth emissao, String cnpj, int modelo, int serie, int numero,
                                      int tipoEmissao, int codigoNumerico) {
        String semDv = "%02d%02d%02d%s%02d%03d%09d%d%08d".formatted(
            cUF, emissao.getYear() % 100, emissao.getMonthValue(), cnpj, modelo, serie, numero, tipoEmissao, codigoNumerico);
        return new ChaveDeAcesso(semDv + dv(semDv));
    }

    public static int dv(String semDv) {
        int soma = 0;
        int peso = 2;
        for (int i = semDv.length() - 1; i >= 0; i--) {
            soma += (semDv.charAt(i) - 48) * peso;
            peso = peso == 9 ? 2 : peso + 1;
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }

    public int digito() {
        return valor.charAt(43) - '0';
    }

    public String id() {
        return "NFe" + valor;
    }

    @Override
    public String toString() {
        return valor;
    }
}
