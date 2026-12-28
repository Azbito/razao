package dev.azbito.razao.invoicing.internal.nfe;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.CertificateParsingException;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import dev.azbito.razao.companies.TaxId;

/** Certificado A1 (PKCS#12): assina a NF-e e identifica a empresa na conexão com a SEFAZ. */
public record DigitalCertificate(PrivateKey privateKey, X509Certificate certificate, List<X509Certificate> chain) {

    /** ICP-Brasil: o CNPJ da pessoa jurídica vem no nome alternativo com o OID 2.16.76.1.3.3. */
    private static final byte[] TAX_ID_OID = {0x06, 0x05, 0x60, 0x4C, 0x01, 0x03, 0x03};
    private static final Pattern TAX_ID = Pattern.compile("[0-9A-Z]{12}[0-9]{2}");
    private static final Pattern TAX_ID_IN_NAME = Pattern.compile("CN=[^,]*?:([0-9A-Z]{12}[0-9]{2})(?:,|$)");

    public static DigitalCertificate load(byte[] pkcs12, char[] password) {
        try {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(new ByteArrayInputStream(pkcs12), password);
            for (String alias : Collections.list(ks.aliases())) {
                if (ks.isKeyEntry(alias)) {
                    var chain = Stream.of(ks.getCertificateChain(alias)).map(X509Certificate.class::cast).toList();
                    return new DigitalCertificate((PrivateKey) ks.getKey(alias, password), chain.getFirst(), chain);
                }
            }
            throw new InvalidCertificateException("O arquivo PKCS#12 não tem chave privada", null);
        } catch (GeneralSecurityException | IOException | ClassCastException e) {
            throw new InvalidCertificateException("Não foi possível abrir o PKCS#12: senha errada ou arquivo inválido", e);
        }
    }

    /** CNPJ do titular, se o certificado for de pessoa jurídica. */
    public Optional<String> taxId() {
        return fromAlternativeName().or(() -> {
            var name = TAX_ID_IN_NAME.matcher(subject());
            return name.find() ? Optional.of(name.group(1)) : Optional.empty();
        }).filter(TaxId::validCompanyTaxId);
    }

    public String subject() {
        return certificate.getSubjectX500Principal().getName();
    }

    public String issuer() {
        return certificate.getIssuerX500Principal().getName();
    }

    public Instant validFrom() {
        return certificate.getNotBefore().toInstant();
    }

    public Instant validTo() {
        return certificate.getNotAfter().toInstant();
    }

    private Optional<String> fromAlternativeName() {
        Collection<List<?>> names;
        try {
            names = certificate.getSubjectAlternativeNames();
        } catch (CertificateParsingException e) {
            return Optional.empty();
        }
        return Objects.requireNonNullElse(names, List.<List<?>>of()).stream()
            .filter(n -> Integer.valueOf(0).equals(n.getFirst()) && n.get(1) instanceof byte[])
            .map(n -> after((byte[]) n.get(1)))
            .filter(Objects::nonNull)
            .map(TAX_ID::matcher)
            .filter(m -> m.find())
            .map(m -> m.group())
            .findFirst();
    }

    /** O que vem depois do OID, como texto. Nulo se o nome for de outro tipo. */
    private static String after(byte[] der) {
        for (int i = 0; i + TAX_ID_OID.length <= der.length; i++) {
            if (Arrays.equals(der, i, i + TAX_ID_OID.length, TAX_ID_OID, 0, TAX_ID_OID.length)) {
                return new String(der, i + TAX_ID_OID.length, der.length - i - TAX_ID_OID.length, StandardCharsets.ISO_8859_1);
            }
        }
        return null;
    }

    public static final class InvalidCertificateException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        InvalidCertificateException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
