package dev.azbito.razao.companies;


/** CPF ou CNPJ (inclusive alfanumérico) do destinatário. */
public final class TaxId {

    private TaxId() {
    }

    public static String normalize(String taxId) {
        return taxId == null ? null : taxId.replaceAll("[./\\-\\s]", "").toUpperCase();
    }

    /** CPF (11 posições) ou CNPJ (14) com dígitos certos. */
    public static boolean valid(String taxId) {
        return taxId != null && (taxId.length() == 11 ? validPersonTaxId(taxId) : validCompanyTaxId(taxId));
    }

    public static boolean validCompanyTaxId(String taxId) {
        try {
            CompanyTaxId.of(taxId);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public static boolean validPersonTaxId(String personTaxId) {
        if (personTaxId == null || !personTaxId.matches("\\d{11}") || personTaxId.chars().distinct().count() == 1) {
            return false;
        }
        return checkDigit(personTaxId, 9) == personTaxId.charAt(9) - '0' && checkDigit(personTaxId, 10) == personTaxId.charAt(10) - '0';
    }

    private static int checkDigit(String personTaxId, int positions) {
        int sum = 0;
        for (int i = 0; i < positions; i++) {
            sum += (personTaxId.charAt(i) - '0') * (positions + 1 - i);
        }
        int remainder = (sum * 10) % 11;
        return remainder == 10 ? 0 : remainder;
    }
}
