package dev.azbito.razao.emissao.internal.nfe;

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
final class SeletorDeChaveX509 extends KeySelector {

    @Override
    public KeySelectorResult select(KeyInfo keyInfo, Purpose purpose, AlgorithmMethod method, XMLCryptoContext context)
        throws KeySelectorException {
        if (keyInfo != null) {
            for (Object item : keyInfo.getContent()) {
                if (item instanceof X509Data dados) {
                    for (Object conteudo : dados.getContent()) {
                        if (conteudo instanceof X509Certificate cert) {
                            Key chave = cert.getPublicKey();
                            return () -> chave;
                        }
                    }
                }
            }
        }
        throw new KeySelectorException("Assinatura sem certificado X.509");
    }
}
