package dev.azbito.razao.invoicing.internal.nfse;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import dev.azbito.razao.invoicing.internal.nfe.NfeText;

import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/** Escrita e leitura no espaço de nomes da NFS-e nacional. A leitura é sempre de filhos diretos. */
final class ServiceXml {

    static final String NS = "http://www.sped.fazenda.gov.br/nfse";
    static final String VERSION = "1.02";
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx");

    private ServiceXml() {
    }

    /** Documento com a raiz {@code name}, já com o atributo de versão. */
    static Element root(String name) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            Document document = factory.newDocumentBuilder().newDocument();
            Element root = document.createElementNS(NS, name);
            root.setAttribute("versao", VERSION);
            document.appendChild(root);
            return root;
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException(e);
        }
    }

    static Element add(Element parent, String name) {
        Element e = parent.getOwnerDocument().createElementNS(NS, name);
        parent.appendChild(e);
        return e;
    }

    static void add(Element parent, String name, Object value) {
        add(parent, name).setTextContent(String.valueOf(value));
    }

    static void addIfPresent(Element parent, String name, @Nullable String value) {
        if (value != null && !value.isBlank()) {
            add(parent, name, value);
        }
    }

    /** Texto limpo no que o leiaute aceita; vazio não vira elemento. */
    static void addText(Element parent, String name, @Nullable String value, int max) {
        addIfPresent(parent, name, NfeText.clean(value, max));
    }

    static void addMoney(Element parent, String name, BigDecimal value) {
        add(parent, name, money(value));
    }

    static void addMoneyIfAny(Element parent, String name, BigDecimal value) {
        if (value.signum() != 0) {
            addMoney(parent, name, value);
        }
    }

    static String money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    static String time(OffsetDateTime at) {
        return DATE_TIME.format(at.truncatedTo(ChronoUnit.SECONDS));
    }

    /** O elemento no fim do caminho; nulo se faltar algum pedaço. */
    static @Nullable Element element(@Nullable Element from, String... path) {
        Element current = from;
        for (String name : path) {
            current = child(current, name);
        }
        return current;
    }

    static @Nullable String text(@Nullable Element from, String... path) {
        Element e = element(from, path);
        return e == null ? null : e.getTextContent().strip();
    }

    /** Zero quando a nota não traz o valor. */
    static BigDecimal amount(@Nullable Element from, String... path) {
        String value = text(from, path);
        return value == null || value.isEmpty() ? BigDecimal.ZERO.setScale(2) : new BigDecimal(value);
    }

    private static @Nullable Element child(@Nullable Element parent, String name) {
        for (Node n = parent == null ? null : parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && name.equals(e.getLocalName())) {
                return e;
            }
        }
        return null;
    }
}
