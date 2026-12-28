package dev.azbito.razao.invoicing.internal.nfe;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import javax.net.ssl.HttpsURLConnection;

import dev.azbito.razao.fiscal.AccessKey;
import dev.azbito.razao.invoicing.internal.nfe.SefazEndpoints.Service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * SEFAZ de verdade: SOAP 1.2 com o certificado da empresa na conexão.
 * <p>
 * Usa {@link HttpsURLConnection} de propósito. Estados como São Paulo e Bahia só pedem o certificado
 * depois de receber o pedido, renegociando o TLS 1.2, e o {@code java.net.http.HttpClient} não faz isso.
 */
public final class SoapSefaz implements SefazGateway {

    private static final Logger log = LoggerFactory.getLogger(SoapSefaz.class);
    private static final String SOAP = "http://www.w3.org/2003/05/soap-envelope";
    private static final int MAX_REPLY = 10 * 1024 * 1024;

    /** Serviço paralisado, consumo indevido, erro não catalogado: não é resposta sobre a nota. */
    private static final Set<String> OUT_OF_SERVICE = Set.of("108", "109", "656", "678", "999");
    private static final Set<String> AUTHORIZED = Set.of("100", "150");
    /** Lote recebido e ainda em processamento, ou a nota já está lá. */
    private static final Set<String> ALREADY_THERE = Set.of("103", "105", "204");
    private static final Set<String> EVENT_REGISTERED = Set.of("135", "136", "155");
    private static final String DUPLICATE_EVENT = "573";

    private final SefazEndpoints endpoints;
    private final SefazTls tls;
    private final Duration connectTimeout;
    private final Duration readTimeout;

    public SoapSefaz(SefazEndpoints endpoints, SefazTls tls, Duration connectTimeout, Duration readTimeout) {
        this.endpoints = endpoints;
        this.tls = tls;
        this.connectTimeout = connectTimeout;
        this.readTimeout = readTimeout;
    }

    @Override
    public Reply authorize(Caller caller, String signedInvoice) {
        Element reply = call(caller, Service.AUTHORIZATION, SefazMessages.batch(signedInvoice), "retEnviNFe");
        String code = child(reply, "cStat");
        Element protocol = Xml.element(reply, "protNFe");
        if (protocol != null) {
            return authorization(protocol);
        }
        return outcome(code, child(reply, "xMotivo"));
    }

    @Override
    public Status query(Caller caller, AccessKey key) {
        Element reply = call(caller, Service.QUERY, SefazMessages.query(caller.environment(), key), "retConsSitNFe");
        String code = child(reply, "cStat");
        String reason = child(reply, "xMotivo");
        outcome(code, reason); // recusa resposta que não é sobre a nota
        Element protocol = Xml.element(reply, "protNFe");
        return new Status(code, reason, protocol == null ? null : authorization(protocol), events(reply));
    }

    @Override
    public Reply sendEvent(Caller caller, String signedEvent) {
        Element reply = call(caller, Service.EVENT, SefazMessages.eventBatch(signedEvent), "retEnvEvento");
        Element event = Xml.element(reply, "retEvento");
        return event == null ? outcome(child(reply, "cStat"), child(reply, "xMotivo")) : event(event);
    }

    @Override
    public Reply serviceStatus(Caller caller) {
        Element reply = call(caller, Service.STATUS, SefazMessages.status(caller), "retConsStatServ");
        String code = child(reply, "cStat");
        return new Reply("107".equals(code) ? Outcome.ACCEPTED : Outcome.REJECTED, code, child(reply, "xMotivo"), null, null, null);
    }

    @Override
    public boolean simulated() {
        return false;
    }

    private static Reply authorization(Element protocol) {
        Element info = Xml.element(protocol, "infProt");
        String code = child(info, "cStat");
        String reason = child(info, "xMotivo");
        return AUTHORIZED.contains(code)
            ? new Reply(Outcome.ACCEPTED, code, reason, child(info, "nProt"), OffsetDateTime.parse(child(info, "dhRecbto")),
                Xml.write(protocol))
            : outcome(code, reason);
    }

    private static Reply event(Element event) {
        Element info = Xml.element(event, "infEvento");
        String code = child(info, "cStat");
        String reason = child(info, "xMotivo");
        if (EVENT_REGISTERED.contains(code)) {
            return new Reply(Outcome.ACCEPTED, code, reason, child(info, "nProt"), OffsetDateTime.parse(child(info, "dhRegEvento")),
                Xml.write(event));
        }
        return DUPLICATE_EVENT.equals(code) ? Reply.askAgain(code, reason) : outcome(code, reason);
    }

    private static List<RegisteredEvent> events(Element reply) {
        var found = new ArrayList<RegisteredEvent>();
        var nodes = reply.getElementsByTagNameNS(InvoiceXmlBuilder.NS, "procEventoNFe");
        for (int i = 0; i < nodes.getLength(); i++) {
            Element event = Xml.element((Element) nodes.item(i), "retEvento");
            Element info = event == null ? null : Xml.element(event, "infEvento");
            if (info != null && EVENT_REGISTERED.contains(child(info, "cStat"))) {
                String sequence = child(info, "nSeqEvento");
                found.add(new RegisteredEvent(child(info, "tpEvento"), sequence == null ? 1 : Integer.parseInt(sequence), event(event)));
            }
        }
        return List.copyOf(found);
    }

    private static Reply outcome(String code, String reason) {
        if (OUT_OF_SERVICE.contains(code)) {
            throw new SefazUnavailableException("SEFAZ respondeu " + code + " - " + reason, null);
        }
        return ALREADY_THERE.contains(code) ? Reply.askAgain(code, reason) : Reply.refused(code, reason);
    }

    private Element call(Caller caller, Service service, String message, String expected) {
        URI address = endpoints.of(caller.state(), caller.environment(), service);
        String envelope = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><soap12:Envelope xmlns:soap12=\"" + SOAP
            + "\"><soap12:Body><nfeDadosMsg xmlns=\"" + service.namespace() + "\">" + message
            + "</nfeDadosMsg></soap12:Body></soap12:Envelope>";
        long start = System.nanoTime();
        try {
            byte[] body = post(address, caller, service, envelope.getBytes(StandardCharsets.UTF_8));
            Element reply = Xml.element(Xml.read(new String(body, StandardCharsets.UTF_8)).getDocumentElement(), expected);
            if (reply == null) {
                throw new SefazUnavailableException("Resposta de " + address.getHost() + " sem " + expected, null);
            }
            return reply;
        } catch (IOException | IllegalArgumentException e) {
            throw new SefazUnavailableException("Sem resposta válida de " + address.getHost() + ": " + e.getMessage(), e);
        } finally {
            log.info("SEFAZ {} {} em {} ms", service, address.getHost(), Duration.ofNanos(System.nanoTime() - start).toMillis());
        }
    }

    private byte[] post(URI address, Caller caller, Service service, byte[] body) throws IOException {
        var connection = (HttpsURLConnection) address.toURL().openConnection();
        try {
            connection.setSSLSocketFactory(tls.context(caller.certificate()).getSocketFactory());
            connection.setConnectTimeout((int) connectTimeout.toMillis());
            connection.setReadTimeout((int) readTimeout.toMillis());
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type",
                "application/soap+xml; charset=utf-8; action=\"" + service.namespace() + "/" + service.method + "\"");
            // Tamanho fixo também impede o Java de repetir o POST sozinho quando a conexão cai.
            connection.setFixedLengthStreamingMode(body.length);
            connection.setDoOutput(true);
            try (var out = connection.getOutputStream()) {
                out.write(body);
            }
            int status = connection.getResponseCode();
            try (InputStream in = status < 400 ? connection.getInputStream() : connection.getErrorStream()) {
                byte[] reply = in == null ? new byte[0] : in.readNBytes(MAX_REPLY);
                if (status != 200) {
                    throw new IOException("HTTP " + status + " " + start(reply));
                }
                return reply;
            }
        } finally {
            connection.disconnect(); // a conexão carrega a identidade da empresa: não volta para o reuso
        }
    }

    private static String start(byte[] reply) {
        String text = new String(reply, StandardCharsets.UTF_8).replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").strip();
        return text.substring(0, Math.min(text.length(), 200));
    }

    /** Só entre os filhos diretos: o mesmo nome aparece em vários níveis da resposta. */
    static String child(Element parent, String name) {
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && name.equals(e.getLocalName())) {
                return e.getTextContent().strip();
            }
        }
        return null;
    }
}
