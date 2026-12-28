package dev.azbito.razao.invoicing.internal.nfe;

import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/**
 * Conexão segura com a SEFAZ. Quase todos os estados usam certificado de servidor da ICP-Brasil, que o
 * Java não traz: as raízes v5 e v10 vêm em {@code nfe/trust} (conferidas com a lista de confiança do
 * Windows) e são somadas às do Java. Nada é aceito sem conferir a cadeia.
 */
public final class SefazTls {

    private static final String[] ROOTS = {"ICP-Brasilv5.crt", "ICP-Brasilv10.crt"};

    private final TrustManager[] trust;

    /** @param extraRoots raízes a mais, para quando a ICP-Brasil trocar a dela */
    public SefazTls(List<X509Certificate> extraRoots) {
        try {
            var roots = new ArrayList<X509Certificate>(extraRoots);
            var factory = CertificateFactory.getInstance("X.509");
            for (String root : ROOTS) {
                try (InputStream in = Objects.requireNonNull(SefazTls.class.getResourceAsStream("/nfe/trust/" + root), root)) {
                    roots.add((X509Certificate) factory.generateCertificate(in));
                }
            }
            for (TrustManager manager : managers(null)) {
                if (manager instanceof X509TrustManager java) {
                    roots.addAll(Arrays.asList(java.getAcceptedIssuers()));
                }
            }
            KeyStore store = KeyStore.getInstance("PKCS12");
            store.load(null, null);
            for (int i = 0; i < roots.size(); i++) {
                store.setCertificateEntry("root-" + i, roots.get(i));
            }
            this.trust = managers(store);
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException("Não foi possível montar as raízes de confiança da SEFAZ", e);
        }
    }

    private static TrustManager[] managers(KeyStore store) throws GeneralSecurityException {
        var factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        factory.init(store);
        return factory.getTrustManagers();
    }

    /** Apresenta o certificado da empresa quando o servidor pedir. */
    public SSLContext context(DigitalCertificate certificate) {
        try {
            char[] password = new char[0];
            KeyStore store = KeyStore.getInstance("PKCS12");
            store.load(null, null);
            store.setKeyEntry("company", certificate.privateKey(), password, certificate.chain().toArray(Certificate[]::new));
            var keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            keys.init(store, password);
            // Vários estados só aceitam TLS 1.2 e pedem o certificado no meio da conexão, o que o 1.3 não permite.
            SSLContext context = SSLContext.getInstance("TLSv1.2");
            context.init(keys.getKeyManagers(), trust, null);
            return context;
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException("Certificado da empresa não serve para a conexão com a SEFAZ", e);
        }
    }
}
