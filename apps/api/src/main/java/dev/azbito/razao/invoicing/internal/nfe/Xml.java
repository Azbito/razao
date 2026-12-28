package dev.azbito.razao.invoicing.internal.nfe;

import java.io.StringWriter;

import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import dev.azbito.razao.platform.xml.SafeXml;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

/** Leitura e escrita de XML sem DTD nem entidades externas (XXE). */
public final class Xml {

    private Xml() {
    }

    public static Document read(String xml) {
        return SafeXml.read(xml);
    }

    /** Sem quebras de linha nem indentação: a SEFAZ rejeita espaços entre as tags. */
    public static String write(Document doc) {
        try {
            var t = TransformerFactory.newInstance().newTransformer();
            t.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            t.setOutputProperty(OutputKeys.INDENT, "no");
            var out = new StringWriter();
            t.transform(new DOMSource(doc), new StreamResult(out));
            return out.toString();
        } catch (TransformerException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Um trecho do documento, com os espaços de nome que ele herda e sem a declaração XML. */
    public static String write(Element element) {
        try {
            var t = TransformerFactory.newInstance().newTransformer();
            t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            t.setOutputProperty(OutputKeys.INDENT, "no");
            var out = new StringWriter();
            t.transform(new DOMSource(element), new StreamResult(out));
            return out.toString();
        } catch (TransformerException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String withoutProlog(String xml) {
        return xml.replaceFirst("^\\s*<\\?xml[^>]*\\?>\\s*", "");
    }

    /** O primeiro elemento da NF-e com este nome, em qualquer nível abaixo de {@code parent}; nulo se não houver. */
    public static Element element(Element parent, String name) {
        return (Element) parent.getElementsByTagNameNS(InvoiceXmlBuilder.NS, name).item(0);
    }

    public static String text(Element parent, String name) {
        var nodes = parent.getElementsByTagNameNS(InvoiceXmlBuilder.NS, name);
        return nodes.getLength() == 0 ? null : nodes.item(0).getTextContent();
    }
}
