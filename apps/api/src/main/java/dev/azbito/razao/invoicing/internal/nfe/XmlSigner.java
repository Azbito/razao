package dev.azbito.razao.invoicing.internal.nfe;

import java.security.GeneralSecurityException;
import java.util.List;

import javax.xml.crypto.MarshalException;
import javax.xml.crypto.dsig.CanonicalizationMethod;
import javax.xml.crypto.dsig.DigestMethod;
import javax.xml.crypto.dsig.Reference;
import javax.xml.crypto.dsig.SignatureMethod;
import javax.xml.crypto.dsig.SignedInfo;
import javax.xml.crypto.dsig.Transform;
import javax.xml.crypto.dsig.XMLSignature;
import javax.xml.crypto.dsig.XMLSignatureException;
import javax.xml.crypto.dsig.XMLSignatureFactory;
import javax.xml.crypto.dsig.dom.DOMSignContext;
import javax.xml.crypto.dsig.dom.DOMValidateContext;
import javax.xml.crypto.dsig.keyinfo.KeyInfoFactory;
import javax.xml.crypto.dsig.spec.C14NMethodParameterSpec;
import javax.xml.crypto.dsig.spec.TransformParameterSpec;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Assinatura XMLDSig no padrão da NF-e, da NFS-e e dos eventos delas: enveloped, C14N inclusivo, RSA-SHA1 e
 * digest SHA-1, referência ao Id do elemento assinado e certificado no KeyInfo. SHA-1 não é escolha do sistema:
 * é o que o Manual de Orientação do Contribuinte exige.
 */
public final class XmlSigner {

    private final XMLSignatureFactory factory = XMLSignatureFactory.getInstance("DOM");

    /** Assina o {@code infNFe}; a assinatura entra como último filho de {@code NFe}. */
    public void sign(Document doc, DigitalCertificate certificate) {
        sign(doc, "infNFe", certificate);
    }

    /** @param signed elemento com o atributo {@code Id}, filho da raiz que recebe a assinatura */
    public void sign(Document doc, String signed, DigitalCertificate certificate) {
        Element root = doc.getDocumentElement();
        Element inf = (Element) root.getElementsByTagNameNS(root.getNamespaceURI(), signed).item(0);
        inf.setIdAttribute("Id", true);
        try {
            List<Transform> transforms = List.of(
                factory.newTransform(Transform.ENVELOPED, (TransformParameterSpec) null),
                factory.newTransform(CanonicalizationMethod.INCLUSIVE, (TransformParameterSpec) null));
            Reference ref = factory.newReference("#" + inf.getAttribute("Id"),
                factory.newDigestMethod(DigestMethod.SHA1, null), transforms, null, null);
            SignedInfo info = factory.newSignedInfo(
                factory.newCanonicalizationMethod(CanonicalizationMethod.INCLUSIVE, (C14NMethodParameterSpec) null),
                factory.newSignatureMethod(SignatureMethod.RSA_SHA1, null),
                List.of(ref));
            KeyInfoFactory kif = factory.getKeyInfoFactory();
            var keyInfo = kif.newKeyInfo(List.of(kif.newX509Data(List.of(certificate.certificate()))));
            factory.newXMLSignature(info, keyInfo).sign(new DOMSignContext(certificate.privateKey(), root));
            removeLineBreaks(doc);
        } catch (GeneralSecurityException | MarshalException | XMLSignatureException e) {
            throw new IllegalStateException("Falha ao assinar o XML", e);
        }
    }

    /**
     * O JDK quebra o Base64 em linhas de 76 caracteres ({@code &#13;} + LF). A SEFAZ rejeita
     * caracteres de edição entre as tags. SignatureValue e X509Certificate não fazem parte do que é
     * assinado, então tirar as quebras não invalida a assinatura (o teste confere).
     */
    private static void removeLineBreaks(Document doc) {
        for (String tag : new String[] {"SignatureValue", "X509Certificate"}) {
            var nodes = doc.getElementsByTagNameNS(XMLSignature.XMLNS, tag);
            for (int i = 0; i < nodes.getLength(); i++) {
                var node = nodes.item(i);
                node.setTextContent(node.getTextContent().replaceAll("\\s", ""));
            }
        }
    }

    /** O documento tem uma única assinatura, e o elemento assinado não mudou depois dela. */
    public static boolean valid(Document doc, Element signed) {
        signed.setIdAttribute("Id", true);
        var signatures = doc.getElementsByTagNameNS(XMLSignature.XMLNS, "Signature");
        if (signatures.getLength() != 1) {
            return false;
        }
        try {
            var context = new DOMValidateContext(new X509KeySelector(), signatures.item(0));
            // O padrão da NF-e e da NFS-e é RSA-SHA1, que o modo seguro do JDK recusa na validação.
            context.setProperty("org.jcp.xml.dsig.secureValidation", Boolean.FALSE);
            return XMLSignatureFactory.getInstance("DOM").unmarshalXMLSignature(context).validate(context);
        } catch (Exception e) {
            return false;
        }
    }
}
