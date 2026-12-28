package dev.azbito.razao.platform.xml;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Document;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/** Leitura de XML sem DTD nem entidades externas (XXE). */
public final class SafeXml {

    private SafeXml() {
    }

    /** @throws IllegalArgumentException se não for um XML bem formado */
    public static Document read(String xml) {
        return read(new InputSource(new StringReader(xml)));
    }

    /** Dos bytes do arquivo: a codificação é a que o próprio XML declara. */
    public static Document read(byte[] xml) {
        return read(new InputSource(new ByteArrayInputStream(xml)));
    }

    private static Document read(InputSource source) {
        try {
            return builder().parse(source);
        } catch (SAXException | IOException e) {
            throw new IllegalArgumentException("XML inválido: " + e.getMessage(), e);
        }
    }

    private static DocumentBuilder builder() {
        try {
            var f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            var builder = f.newDocumentBuilder();
            builder.setErrorHandler(null); // o erro vira exceção; sem isto o JDK também escreve na saída de erro
            return builder;
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException(e);
        }
    }
}
