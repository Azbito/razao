package dev.azbito.razao.emissao.internal.nfe;

import java.io.IOException;
import java.io.StringReader;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

/**
 * Valida contra os XSD oficiais da NF-e (pacote com os grupos da reforma tributária), que ficam
 * em {@code resources/nfe/schemas}. É a mesma validação que a SEFAZ faz antes de qualquer regra
 * de negócio (rejeição 225).
 */
public final class ValidadorSchema {

    private final Schema nfe;
    private final Schema nfeProc;

    public ValidadorSchema() {
        this.nfe = carregar("nfe/schemas/nfe_v4.00.xsd");
        this.nfeProc = carregar("nfe/schemas/procNFe_v4.00.xsd");
    }

    public List<String> validarNfe(String xml) {
        return validar(nfe, xml);
    }

    public List<String> validarNfeProc(String xml) {
        return validar(nfeProc, xml);
    }

    private static List<String> validar(Schema schema, String xml) {
        var erros = new ArrayList<String>();
        var validador = schema.newValidator();
        validador.setErrorHandler(new ErrorHandler() {
            @Override
            public void warning(SAXParseException e) {
            }

            @Override
            public void error(SAXParseException e) {
                erros.add(e.getMessage());
            }

            @Override
            public void fatalError(SAXParseException e) {
                erros.add(e.getMessage());
            }
        });
        try {
            validador.validate(new StreamSource(new StringReader(xml)));
        } catch (SAXException | IOException e) {
            if (erros.isEmpty()) {
                erros.add(e.getMessage());
            }
        }
        return List.copyOf(erros);
    }

    private static Schema carregar(String caminho) {
        URL url = Objects.requireNonNull(ValidadorSchema.class.getClassLoader().getResource(caminho), caminho);
        try {
            var fabrica = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            return fabrica.newSchema(url);
        } catch (SAXException e) {
            throw new IllegalStateException("XSD inválido: " + caminho, e);
        }
    }
}
