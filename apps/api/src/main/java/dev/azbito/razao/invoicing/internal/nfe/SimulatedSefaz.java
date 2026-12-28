package dev.azbito.razao.invoicing.internal.nfe;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import javax.xml.crypto.dsig.XMLSignature;

import dev.azbito.razao.companies.TaxId;
import dev.azbito.razao.fiscal.AccessKey;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * SEFAZ local, para desenvolvimento e testes: valida o XML contra o XSD, confere a assinatura e a
 * chave de acesso e aplica algumas regras de rejeição com os códigos oficiais. Guarda em memória o que
 * recebeu, para responder à consulta e aos eventos. Não substitui a homologação da SEFAZ.
 */
public final class SimulatedSefaz implements SefazGateway {

    static final String APPLICATION_VERSION = "RAZAO-SEFAZ-SIM";
    private static final String NS_DSIG = XMLSignature.XMLNS;
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx");
    private static final Duration CLOCK_TOLERANCE = Duration.ofMinutes(5);

    private final SchemaValidator schema;
    private final Clock clock;
    private final boolean acceptsProduction;
    private final Map<String, Received> received = new ConcurrentHashMap<>();

    /** @param acceptsProduction aceita {@code tpAmb=1}, para demonstrar o caminho até a contabilidade */
    public SimulatedSefaz(SchemaValidator schema, Clock clock, boolean acceptsProduction) {
        this.schema = schema;
        this.clock = clock;
        this.acceptsProduction = acceptsProduction;
    }

    @Override
    public boolean simulated() {
        return true;
    }

    @Override
    public Reply serviceStatus(Caller caller) {
        return new Reply(Outcome.ACCEPTED, "107", "Servico em Operacao (SEFAZ simulada)", null, null, null);
    }

    @Override
    public Reply authorize(Caller caller, String signedXml) {
        OffsetDateTime receivedAt = now();
        List<String> schemaErrors = schema.validateInvoice(signedXml);
        if (!schemaErrors.isEmpty()) {
            return Reply.refused("225", "Rejeição: Falha no Schema XML da NF-e: " + schemaErrors.getFirst());
        }
        Document doc = Xml.read(signedXml);
        Element inf = Xml.element(doc.getDocumentElement(), "infNFe");
        if (!XmlSigner.valid(doc, inf)) {
            return Reply.refused("297", "Rejeição: Assinatura difere do calculado");
        }
        String key = inf.getAttribute("Id").substring(3);
        try {
            new AccessKey(key);
        } catch (IllegalArgumentException e) {
            return Reply.refused("236", "Rejeição: Chave de Acesso com dígito verificador inválido");
        }
        Element ide = Xml.element(inf, "ide");
        Element emit = Xml.element(inf, "emit");
        String expected = "%s%s%s%s%03d%09d%s%s".formatted(
            Xml.text(ide, "cUF"), Xml.text(ide, "dhEmi").substring(2, 4) + Xml.text(ide, "dhEmi").substring(5, 7),
            Xml.text(emit, "CNPJ"), Xml.text(ide, "mod"), Integer.parseInt(Xml.text(ide, "serie")),
            Integer.parseInt(Xml.text(ide, "nNF")), Xml.text(ide, "tpEmis"), Xml.text(ide, "cNF"));
        if (!key.startsWith(expected)) {
            return Reply.refused("502",
                "Rejeição: Erro na Chave de Acesso - Campo Id não corresponde à concatenação dos campos correspondentes");
        }
        if (!acceptsProduction && !"2".equals(Xml.text(ide, "tpAmb"))) {
            return Reply.refused("252", "Rejeição: Ambiente informado diverge do Ambiente de recebimento");
        }
        if (OffsetDateTime.parse(Xml.text(ide, "dhEmi")).isAfter(receivedAt.plus(CLOCK_TOLERANCE))) {
            return Reply.refused("703", "Rejeição: Data-Hora de Emissão posterior ao horário de recebimento");
        }
        Element dest = Xml.element(inf, "dest");
        String recipientCompanyTaxId = Xml.text(dest, "CNPJ");
        if (recipientCompanyTaxId != null && !TaxId.validCompanyTaxId(recipientCompanyTaxId)) {
            return Reply.refused("208", "Rejeição: CNPJ do destinatário inválido");
        }
        String recipientPersonTaxId = Xml.text(dest, "CPF");
        if (recipientPersonTaxId != null && !TaxId.validPersonTaxId(recipientPersonTaxId)) {
            return Reply.refused("237", "Rejeição: CPF do destinatário inválido");
        }
        boolean nonTaxpayer = "9".equals(Xml.text(dest, "indIEDest"));
        if (nonTaxpayer && "0".equals(Xml.text(ide, "indFinal"))) {
            return Reply.refused("696", "Rejeição: Operação com não contribuinte deve indicar operação com consumidor final");
        }
        if (nonTaxpayer && "2".equals(Xml.text(ide, "idDest")) && "3".equals(Xml.text(emit, "CRT"))
            && Xml.text(inf, "vICMS") != null && !"0.00".equals(Xml.text(Xml.element(inf, "ICMSTot"), "vICMS"))
            && Xml.element(inf, "ICMSUFDest") == null) {
            return Reply.refused("694", "Rejeição: Não informado o grupo de ICMS para a UF de destino");
        }
        String number = key.substring(0, 34) + Xml.text(ide, "tpAmb");
        String digest = doc.getElementsByTagNameNS(NS_DSIG, "DigestValue").item(0).getTextContent();
        String protocol = protocol(key, receivedAt);
        String reason = "Autorizado o uso da NF-e";
        var reply = new Reply(Outcome.ACCEPTED, "100", reason, protocol, receivedAt, """
            <protNFe xmlns="%s" versao="4.00"><infProt><tpAmb>%s</tpAmb><verAplic>%s</verAplic><chNFe>%s</chNFe>\
            <dhRecbto>%s</dhRecbto><nProt>%s</nProt><digVal>%s</digVal><cStat>100</cStat><xMotivo>%s</xMotivo></infProt></protNFe>"""
            .formatted(InvoiceXmlBuilder.NS, Xml.text(ide, "tpAmb"), APPLICATION_VERSION, key, DATE_TIME.format(receivedAt), protocol,
                digest, reason));
        var other = received.putIfAbsent(number, new Received(key, reply, new ArrayList<>()));
        if (other != null) {
            return other.key().equals(key)
                ? Reply.askAgain("204", "Rejeição: Duplicidade de NF-e")
                : Reply.refused("539", "Rejeição: Duplicidade de NF-e, com diferença na Chave de Acesso [chNFe:" + other.key() + "]");
        }
        return reply;
    }

    @Override
    public Status query(Caller caller, AccessKey key) {
        var note = received.get(key.value().substring(0, 34) + caller.environment().code);
        if (note == null || !note.key().equals(key.value())) {
            return new Status("217", "Rejeição: NF-e não consta na base de dados da SEFAZ", null, List.of());
        }
        synchronized (note) {
            boolean cancelled = note.cancelled();
            return new Status(cancelled ? "101" : "100", cancelled ? "Cancelamento de NF-e homologado" : note.reply().reason(),
                note.reply(), List.copyOf(note.events()));
        }
    }

    @Override
    public Reply sendEvent(Caller caller, String signedEvent) {
        Document doc = Xml.read(signedEvent);
        Element info = Xml.element(doc.getDocumentElement(), "infEvento");
        String type = Xml.text(info, "tpEvento");
        if (!XmlSigner.valid(doc, info)) {
            return Reply.refused("297", "Rejeição: Assinatura difere do calculado");
        }
        String key = Xml.text(info, "chNFe");
        var note = received.get(key.substring(0, 34) + Xml.text(info, "tpAmb"));
        if (note == null) {
            return Reply.refused("494", "Rejeição: Chave de Acesso inexistente");
        }
        int sequence = Integer.parseInt(Xml.text(info, "nSeqEvento"));
        synchronized (note) {
            if (note.events().stream().anyMatch(e -> e.type().equals(type) && e.sequence() == sequence)) {
                return Reply.askAgain("573", "Rejeição: Duplicidade de Evento");
            }
            if (note.cancelled()) {
                return Reply.refused("580", "Rejeição: O evento exige uma NF-e autorizada");
            }
            OffsetDateTime at = now();
            if (SefazMessages.EventType.CANCELLATION.code.equals(type) && at.isAfter(note.reply().at().plusHours(24))) {
                return Reply.refused("501", "Rejeição: Prazo de Cancelamento Superior ao Previsto na Legislação");
            }
            String protocol = protocol(key, at);
            String reason = "Evento registrado e vinculado a NF-e";
            var reply = new Reply(Outcome.ACCEPTED, "135", reason, protocol, at, """
                <retEvento xmlns="%s" versao="1.00"><infEvento><tpAmb>%s</tpAmb><verAplic>%s</verAplic><cOrgao>%s</cOrgao>\
                <cStat>135</cStat><xMotivo>%s</xMotivo><chNFe>%s</chNFe><tpEvento>%s</tpEvento><xEvento>%s</xEvento>\
                <nSeqEvento>%d</nSeqEvento><dhRegEvento>%s</dhRegEvento><nProt>%s</nProt></infEvento></retEvento>"""
                .formatted(InvoiceXmlBuilder.NS, Xml.text(info, "tpAmb"), APPLICATION_VERSION, key.substring(0, 2), reason, key, type,
                    Xml.text(info, "descEvento"), sequence, DATE_TIME.format(at), protocol));
            note.events().add(new RegisteredEvent(type, sequence, reply));
            return reply;
        }
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock.withZone(ZoneId.of("America/Sao_Paulo"))).truncatedTo(ChronoUnit.SECONDS);
    }

    private static String protocol(String key, OffsetDateTime at) {
        return "1%s%02d%010d".formatted(key.substring(0, 2), at.getYear() % 100, ThreadLocalRandom.current().nextLong(10_000_000_000L));
    }

    private record Received(String key, Reply reply, List<RegisteredEvent> events) {

        boolean cancelled() {
            return events.stream().anyMatch(e -> SefazMessages.EventType.CANCELLATION.code.equals(e.type()));
        }
    }
}
