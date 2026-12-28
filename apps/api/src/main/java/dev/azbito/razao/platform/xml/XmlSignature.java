package dev.azbito.razao.platform.xml;

import java.security.PublicKey;
import java.security.cert.X509Certificate;
import java.util.Optional;
import java.util.Set;

import javax.xml.crypto.AlgorithmMethod;
import javax.xml.crypto.KeySelector;
import javax.xml.crypto.KeySelectorResult;
import javax.xml.crypto.MarshalException;
import javax.xml.crypto.XMLCryptoContext;
import javax.xml.crypto.dsig.XMLSignatureException;
import javax.xml.crypto.dsig.XMLSignatureFactory;
import javax.xml.crypto.dsig.dom.DOMValidateContext;
import javax.xml.crypto.dsig.keyinfo.KeyInfo;
import javax.xml.crypto.dsig.keyinfo.X509Data;

import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Confere se um XML fiscal continua como foi assinado. Diz que o conteúdo não mudou desde a assinatura,
 * não que o certificado é legítimo: quem atesta a nota é a SEFAZ, pela chave de acesso.
 */
public final class XmlSignature {

    private static final String DSIG = "http://www.w3.org/2000/09/xmldsig#";
    /** Os únicos passos do padrão fiscal. XSLT e XPath, que executariam código do arquivo, ficam de fora. */
    private static final Set<String> TRANSFORMS = Set.of("http://www.w3.org/2000/09/xmldsig#enveloped-signature",
        "http://www.w3.org/TR/2001/REC-xml-c14n-20010315", "http://www.w3.org/TR/2001/REC-xml-c14n-20010315#WithComments",
        "http://www.w3.org/2001/10/xml-exc-c14n#");

    private XmlSignature() {
    }

    /** @param signed elemento com {@code Id}; a assinatura é irmã dele */
    public static boolean intact(Element signed) {
        Element signature = sibling(signed);
        String id = signed.getAttribute("Id");
        if (signature == null || id.isEmpty() || !references(signature, id)) {
            return false;
        }
        signed.setIdAttribute("Id", true);
        try {
            var context = new DOMValidateContext(new EmbeddedCertificate(), signature);
            // O padrão nacional ainda usa SHA-1, que a política do Java recusa. O que ela mais protege foi conferido acima.
            context.setProperty("org.jcp.xml.dsig.secureValidation", false);
            return XMLSignatureFactory.getInstance("DOM").unmarshalXMLSignature(context).validate(context);
        } catch (MarshalException | XMLSignatureException | RuntimeException e) {
            return false;
        }
    }

    /** O resumo do conteúdo que foi assinado; a SEFAZ o repete no protocolo. */
    public static Optional<String> digest(Element signed) {
        return Optional.ofNullable(sibling(signed))
            .map(s -> (Element) s.getElementsByTagNameNS(DSIG, "DigestValue").item(0))
            .map(e -> e.getTextContent().replaceAll("\\s", ""));
    }

    /** Uma referência só, para este elemento: assinatura de outro pedaço do arquivo não vale. */
    private static boolean references(Element signature, String id) {
        var references = signature.getElementsByTagNameNS(DSIG, "Reference");
        if (references.getLength() != 1 || !("#" + id).equals(((Element) references.item(0)).getAttribute("URI"))) {
            return false;
        }
        var transforms = signature.getElementsByTagNameNS(DSIG, "Transform");
        for (int i = 0; i < transforms.getLength(); i++) {
            if (!TRANSFORMS.contains(((Element) transforms.item(i)).getAttribute("Algorithm"))) {
                return false;
            }
        }
        return true;
    }

    private static Element sibling(Element signed) {
        for (Node n = signed.getNextSibling(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && DSIG.equals(e.getNamespaceURI()) && "Signature".equals(e.getLocalName())) {
                return e;
            }
        }
        return null;
    }

    private static final class EmbeddedCertificate extends KeySelector {

        @Override
        public KeySelectorResult select(KeyInfo info, Purpose purpose, AlgorithmMethod method, XMLCryptoContext context) {
            PublicKey key = info == null ? null : info.getContent().stream()
                .filter(X509Data.class::isInstance).flatMap(d -> ((X509Data) d).getContent().stream())
                .filter(X509Certificate.class::isInstance).map(c -> ((X509Certificate) c).getPublicKey())
                .findFirst().orElse(null);
            return () -> key;
        }
    }
}
