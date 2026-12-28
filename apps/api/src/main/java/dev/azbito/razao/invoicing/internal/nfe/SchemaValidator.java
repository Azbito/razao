package dev.azbito.razao.invoicing.internal.nfe;

import java.io.IOException;
import java.io.StringReader;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

/**
 * Valida contra os XSD oficiais da NF-e e da NFS-e nacional (com os grupos da reforma tributária), que
 * ficam em {@code resources/nfe/schemas} e {@code resources/nfse/schemas}. É a mesma validação que a SEFAZ faz antes de qualquer regra
 * de negócio (rejeição 225).
 */
public final class SchemaValidator {

    /** Cada mensagem trocada com a SEFAZ ou com o sistema nacional da NFS-e, e o esquema oficial dela. */
    public enum Message {
        INVOICE("nfe/schemas/nfe_v4.00.xsd"), AUTHORIZED_INVOICE("nfe/schemas/procNFe_v4.00.xsd"), BATCH("nfe/schemas/enviNFe_v4.00.xsd"),
        QUERY("nfe/schemas/consSitNFe_v4.00.xsd"), STATUS("nfe/schemas/consStatServ_v4.00.xsd"),
        CANCELLATION("nfe/schemas/eventoCancNFe_v1.00.xsd"), REGISTERED_CANCELLATION("nfe/schemas/procEventoCancNFe_v1.00.xsd"),
        CANCELLATION_BATCH("nfe/schemas/envEventoCancNFe_v1.00.xsd"),
        CORRECTION("nfe/schemas/CCe_v1.00.xsd"), REGISTERED_CORRECTION("nfe/schemas/procCCeNFe_v1.00.xsd"),
        SERVICE_DECLARATION("nfse/schemas/DPS_v1.02.xsd"), SERVICE_INVOICE("nfse/schemas/NFSe_v1.02.xsd"),
        SERVICE_EVENT_REQUEST("nfse/schemas/pedRegEvento_v1.02.xsd"), SERVICE_EVENT("nfse/schemas/evento_v1.02.xsd");

        private final String file;

        Message(String file) {
            this.file = file;
        }
    }

    private final Map<Message, Schema> schemas = new ConcurrentHashMap<>();

    /** Já carrega o da nota: ler o XSD leva segundos, e a primeira emissão não deve pagar por isso. */
    public SchemaValidator() {
        schemas.put(Message.INVOICE, load(Message.INVOICE.file));
    }

    /** @return erros encontrados; vazio quando o XML é válido */
    public List<String> validate(Message message, String xml) {
        return validate(schemas.computeIfAbsent(message, m -> load(m.file)), xml);
    }

    public List<String> validateInvoice(String xml) {
        return validate(Message.INVOICE, xml);
    }

    public List<String> validateAuthorized(String xml) {
        return validate(Message.AUTHORIZED_INVOICE, xml);
    }

    private static List<String> validate(Schema schema, String xml) {
        var errors = new ArrayList<String>();
        var validator = schema.newValidator();
        validator.setErrorHandler(new ErrorHandler() {
            @Override
            public void warning(SAXParseException e) {
            }

            @Override
            public void error(SAXParseException e) {
                errors.add(e.getMessage());
            }

            @Override
            public void fatalError(SAXParseException e) {
                errors.add(e.getMessage());
            }
        });
        try {
            validator.validate(new StreamSource(new StringReader(xml)));
        } catch (SAXException | IOException e) {
            if (errors.isEmpty()) {
                errors.add(e.getMessage());
            }
        }
        return List.copyOf(errors);
    }

    private static Schema load(String file) {
        URL url = Objects.requireNonNull(SchemaValidator.class.getClassLoader().getResource(file), file);
        try {
            var factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            return factory.newSchema(url);
        } catch (SAXException e) {
            throw new IllegalStateException("XSD inválido: " + file, e);
        }
    }
}
