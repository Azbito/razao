package dev.azbito.razao.emissao.internal.nfe;

import dev.azbito.razao.empresas.Cnpj;

/** CPF ou CNPJ (inclusive alfanumérico) do destinatário. */
public final class DocumentoFederal {

    private DocumentoFederal() {
    }

    public static String normalizar(String valor) {
        return valor == null ? null : valor.replaceAll("[./\\-\\s]", "").toUpperCase();
    }

    public static boolean cnpjValido(String valor) {
        try {
            Cnpj.de(valor);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public static boolean cpfValido(String cpf) {
        if (cpf == null || !cpf.matches("\\d{11}") || cpf.chars().distinct().count() == 1) {
            return false;
        }
        return digito(cpf, 9) == cpf.charAt(9) - '0' && digito(cpf, 10) == cpf.charAt(10) - '0';
    }

    private static int digito(String cpf, int posicoes) {
        int soma = 0;
        for (int i = 0; i < posicoes; i++) {
            soma += (cpf.charAt(i) - '0') * (posicoes + 1 - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }
}
