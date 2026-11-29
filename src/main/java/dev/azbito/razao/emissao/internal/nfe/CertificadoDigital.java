package dev.azbito.razao.emissao.internal.nfe;

import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Collections;

/** Certificado A1 (PKCS#12) usado para assinar a NF-e. */
public record CertificadoDigital(PrivateKey chavePrivada, X509Certificate certificado) {

    public static CertificadoDigital carregar(InputStream pkcs12, char[] senha) {
        try (pkcs12) {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(pkcs12, senha);
            for (String alias : Collections.list(ks.aliases())) {
                if (ks.isKeyEntry(alias)) {
                    return new CertificadoDigital(
                        (PrivateKey) ks.getKey(alias, senha), (X509Certificate) ks.getCertificate(alias));
                }
            }
            throw new IllegalStateException("O arquivo PKCS#12 não tem chave privada");
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException("Não foi possível carregar o certificado digital", e);
        }
    }
}
