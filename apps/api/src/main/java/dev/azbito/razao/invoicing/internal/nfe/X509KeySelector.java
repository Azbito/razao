package dev.azbito.razao.invoicing.internal.nfe;

import java.security.Key;
import java.security.cert.X509Certificate;

import javax.xml.crypto.AlgorithmMethod;
import javax.xml.crypto.KeySelector;
import javax.xml.crypto.KeySelectorException;
import javax.xml.crypto.KeySelectorResult;
import javax.xml.crypto.XMLCryptoContext;
import javax.xml.crypto.dsig.keyinfo.KeyInfo;
import javax.xml.crypto.dsig.keyinfo.X509Data;

/** Usa a chave pública do certificado que vem no próprio KeyInfo da assinatura. */
final class X509KeySelector extends KeySelector {

    @Override
    public KeySelectorResult select(KeyInfo keyInfo, Purpose purpose, AlgorithmMethod method, XMLCryptoContext context)
        throws KeySelectorException {
        if (keyInfo != null) {
            for (Object item : keyInfo.getContent()) {
                if (item instanceof X509Data data) {
                    for (Object content : data.getContent()) {
                        if (content instanceof X509Certificate cert) {
                            Key key = cert.getPublicKey();
                            return () -> key;
                        }
                    }
                }
            }
        }
        throw new KeySelectorException("Assinatura sem certificado X.509");
    }
}
