package dev.azbito.razao.invoicing.internal.nfe;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

import dev.azbito.razao.companies.StateCode;
import dev.azbito.razao.fiscal.AccessKey;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

/** Mensagens que a SEFAZ troca, fora a própria nota: lote, consulta, eventos e o arquivo final (nfeProc). */
public final class SefazMessages {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx");
    private static final String PROLOG = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>";
    /** Texto fixo exigido na carta de correção. */
    private static final String CORRECTION_TERMS = "A Carta de Correcao e disciplinada pelo paragrafo 1o-A do art. 7o do Convenio S/N, "
        + "de 15 de dezembro de 1970 e pode ser utilizada para regularizacao de erro ocorrido na emissao de documento fiscal, "
        + "desde que o erro nao esteja relacionado com: I - as variaveis que determinam o valor do imposto tais como: base de "
        + "calculo, aliquota, diferenca de preco, quantidade, valor da operacao ou da prestacao; II - a correcao de dados "
        + "cadastrais que implique mudanca do remetente ou do destinatario; III - a data de emissao ou de saida.";

    private SefazMessages() {
    }

    public enum EventType {
        CORRECTION("110110", "Carta de Correcao"),
        CANCELLATION("110111", "Cancelamento");

        public final String code;
        final String description;

        EventType(String code, String description) {
            this.code = code;
            this.description = description;
        }
    }

    /**
     * @param protocol da autorização, só no cancelamento
     * @param text     justificativa do cancelamento ou texto da correção
     */
    public record Event(EventType type, int sequence, AccessKey key, String issuerTaxId, Environment environment,
                        OffsetDateTime at, String protocol, String text) {
    }

    /** Uma nota por lote, em modo síncrono: a resposta já traz o protocolo. */
    static String batch(String signedInvoice) {
        return "<enviNFe xmlns=\"" + InvoiceXmlBuilder.NS + "\" versao=\"4.00\"><idLote>" + batchId() + "</idLote><indSinc>1</indSinc>"
            + Xml.withoutProlog(signedInvoice) + "</enviNFe>";
    }

    static String query(Environment environment, AccessKey key) {
        return "<consSitNFe xmlns=\"" + InvoiceXmlBuilder.NS + "\" versao=\"4.00\"><tpAmb>" + environment.code
            + "</tpAmb><xServ>CONSULTAR</xServ><chNFe>" + key.value() + "</chNFe></consSitNFe>";
    }

    static String status(SefazGateway.Caller caller) {
        return "<consStatServ xmlns=\"" + InvoiceXmlBuilder.NS + "\" versao=\"4.00\"><tpAmb>" + caller.environment().code
            + "</tpAmb><cUF>" + StateCode.of(caller.state()).orElseThrow() + "</cUF><xServ>STATUS</xServ></consStatServ>";
    }

    static String eventBatch(String signedEvent) {
        return "<envEvento xmlns=\"" + InvoiceXmlBuilder.NS + "\" versao=\"1.00\"><idLote>" + batchId() + "</idLote>"
            + Xml.withoutProlog(signedEvent) + "</envEvento>";
    }

    private static long batchId() {
        return ThreadLocalRandom.current().nextLong(1, 1_000_000_000_000_000L);
    }

    /** Evento pronto para assinar no {@code infEvento}. */
    public static Document event(Event e) {
        Document doc = InvoiceXmlBuilder.newDocument();
        Element root = doc.createElementNS(InvoiceXmlBuilder.NS, "evento");
        root.setAttribute("versao", "1.00");
        doc.appendChild(root);
        Element info = add(root, "infEvento", null);
        info.setAttribute("Id", "ID%s%s%02d".formatted(e.type().code, e.key().value(), e.sequence()));
        add(info, "cOrgao", e.key().value().substring(0, 2));
        add(info, "tpAmb", e.environment().code);
        add(info, "CNPJ", e.issuerTaxId());
        add(info, "chNFe", e.key().value());
        add(info, "dhEvento", TIME.format(e.at()));
        add(info, "tpEvento", e.type().code);
        add(info, "nSeqEvento", e.sequence());
        add(info, "verEvento", "1.00");
        Element detail = add(info, "detEvento", null);
        detail.setAttribute("versao", "1.00");
        add(detail, "descEvento", e.type().description);
        if (e.type() == EventType.CANCELLATION) {
            add(detail, "nProt", e.protocol());
            add(detail, "xJust", NfeText.clean(e.text(), 255));
        } else {
            add(detail, "xCorrecao", NfeText.clean(e.text(), 1000));
            add(detail, "xCondUso", CORRECTION_TERMS);
        }
        return doc;
    }

    /** O arquivo com valor jurídico: a nota assinada, sem mudar um byte, e o protocolo da SEFAZ. */
    public static String authorizedInvoice(String signedInvoice, String protocol) {
        return PROLOG + "<nfeProc xmlns=\"" + InvoiceXmlBuilder.NS + "\" versao=\"4.00\">" + Xml.withoutProlog(signedInvoice)
            + Xml.withoutProlog(protocol) + "</nfeProc>";
    }

    public static String registeredEvent(String signedEvent, String reply) {
        return PROLOG + "<procEventoNFe xmlns=\"" + InvoiceXmlBuilder.NS + "\" versao=\"1.00\">" + Xml.withoutProlog(signedEvent)
            + Xml.withoutProlog(reply) + "</procEventoNFe>";
    }

    private static Element add(Element parent, String name, Object text) {
        Element e = parent.getOwnerDocument().createElementNS(InvoiceXmlBuilder.NS, name);
        parent.appendChild(e);
        if (text != null) {
            e.setTextContent(String.valueOf(text));
        }
        return e;
    }
}
