package dev.azbito.razao.emissao.internal.nfe;

import java.security.GeneralSecurityException;
import java.util.List;

import javax.xml.crypto.MarshalException;
import javax.xml.crypto.dsig.CanonicalizationMethod;
import javax.xml.crypto.dsig.DigestMethod;
import javax.xml.crypto.dsig.Reference;
import javax.xml.crypto.dsig.SignatureMethod;
import javax.xml.crypto.dsig.SignedInfo;
import javax.xml.crypto.dsig.Transform;
import javax.xml.crypto.dsig.XMLSignatureException;
import javax.xml.crypto.dsig.XMLSignatureFactory;
import javax.xml.crypto.dsig.dom.DOMSignContext;
import javax.xml.crypto.dsig.keyinfo.KeyInfoFactory;
import javax.xml.crypto.dsig.spec.C14NMethodParameterSpec;
import javax.xml.crypto.dsig.spec.TransformParameterSpec;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Assinatura XMLDSig no padrão da NF-e: enveloped, C14N inclusivo, RSA-SHA1 e digest SHA-1,
 * referência ao Id do {@code infNFe} e certificado no KeyInfo. SHA-1 não é escolha do sistema:
 * é o que o Manual de Orientação do Contribuinte exige.
 */
public final class AssinadorXml {

    private final CertificadoDigital certificado;
    private final XMLSignatureFactory fabrica = XMLSignatureFactory.getInstance("DOM");

    public AssinadorXml(CertificadoDigital certificado) {
        this.certificado = certificado;
    }

    /** Assina o {@code infNFe}; a assinatura entra como último filho de {@code NFe}. */
    public void assinar(Document doc) {
        Element nfe = doc.getDocumentElement();
        Element inf = (Element) nfe.getElementsByTagNameNS(MontadorXmlNfe.NS, "infNFe").item(0);
        inf.setIdAttribute("Id", true);
        try {
            List<Transform> transformacoes = List.of(
                fabrica.newTransform(Transform.ENVELOPED, (TransformParameterSpec) null),
                fabrica.newTransform(CanonicalizationMethod.INCLUSIVE, (TransformParameterSpec) null));
            Reference ref = fabrica.newReference("#" + inf.getAttribute("Id"),
                fabrica.newDigestMethod(DigestMethod.SHA1, null), transformacoes, null, null);
            SignedInfo info = fabrica.newSignedInfo(
                fabrica.newCanonicalizationMethod(CanonicalizationMethod.INCLUSIVE, (C14NMethodParameterSpec) null),
                fabrica.newSignatureMethod(SignatureMethod.RSA_SHA1, null),
                List.of(ref));
            KeyInfoFactory kif = fabrica.getKeyInfoFactory();
            var keyInfo = kif.newKeyInfo(List.of(kif.newX509Data(List.of(certificado.certificado()))));
            fabrica.newXMLSignature(info, keyInfo).sign(new DOMSignContext(certificado.chavePrivada(), nfe));
            removerQuebrasDeLinha(doc);
        } catch (GeneralSecurityException | MarshalException | XMLSignatureException e) {
            throw new IllegalStateException("Falha ao assinar a NF-e", e);
        }
    }

    /**
     * O JDK quebra o Base64 em linhas de 76 caracteres ({@code &#13;} + LF). A SEFAZ rejeita
     * caracteres de edição entre as tags. SignatureValue e X509Certificate não fazem parte do que é
     * assinado, então tirar as quebras não invalida a assinatura (o teste confere).
     */
    private static void removerQuebrasDeLinha(Document doc) {
        for (String tag : new String[] {"SignatureValue", "X509Certificate"}) {
            var nos = doc.getElementsByTagNameNS(javax.xml.crypto.dsig.XMLSignature.XMLNS, tag);
            for (int i = 0; i < nos.getLength(); i++) {
                var no = nos.item(i);
                no.setTextContent(no.getTextContent().replaceAll("\\s", ""));
            }
        }
    }
}
