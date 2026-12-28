package dev.azbito.razao.invoicing.internal.nfe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;

import dev.azbito.razao.TestCertificates;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.invoicing.internal.nfe.SchemaValidator.Message;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway.Caller;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway.Outcome;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway.SefazUnavailableException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * O cliente SOAP contra um servidor HTTPS local que exige o certificado da empresa, dos dois jeitos que
 * os estados fazem: logo no início da conexão ou só depois de receber o pedido (renegociação do TLS 1.2).
 */
class SoapSefazTest {

    enum AsksCertificate { AT_START, AFTER_REQUEST }

    private static final String NS = InvoiceXmlBuilder.NS;
    private static DigitalCertificate company;
    private static DigitalCertificate serverCertificate;
    private static SchemaValidator schema;

    private Server server;

    @BeforeAll
    static void certificates() {
        company = DigitalCertificate.load(TestCertificates.company("11222333000181"), TestCertificates.PASSWORD.toCharArray());
        serverCertificate = DigitalCertificate.load(TestCertificates.server(), TestCertificates.PASSWORD.toCharArray());
        schema = new SchemaValidator();
    }

    @AfterEach
    void stop() throws IOException {
        if (server != null) {
            server.close();
        }
    }

    private SoapSefaz sefaz(AsksCertificate when, int status, String reply) throws Exception {
        server = new Server(when, status, reply);
        return client(List.of(serverCertificate.certificate()));
    }

    private SoapSefaz client(List<X509Certificate> trusted) {
        var services = new Properties();
        services.setProperty("STATE.SP", "LOCAL");
        for (var service : SefazEndpoints.Service.values()) {
            services.setProperty("LOCAL.TEST." + service, "https://localhost:" + server.port() + "/ws/" + service);
        }
        return new SoapSefaz(new SefazEndpoints(services), new SefazTls(trusted), Duration.ofSeconds(5), Duration.ofSeconds(2));
    }

    private static Caller caller() {
        return new Caller("SP", Environment.TEST, company);
    }

    private static String authorized(String key) {
        return envelope("NFeAutorizacao4", """
            <retEnviNFe xmlns="%s" versao="4.00"><tpAmb>2</tpAmb><verAplic>SP_NFE_PL009</verAplic><cStat>104</cStat>\
            <xMotivo>Lote processado</xMotivo><cUF>35</cUF><dhRecbto>2027-04-15T10:01:00-03:00</dhRecbto>%s</retEnviNFe>"""
            .formatted(NS, protocol(key, "100", "Autorizado o uso da NF-e")));
    }

    private static String protocol(String key, String code, String reason) {
        return """
            <protNFe versao="4.00"><infProt><tpAmb>2</tpAmb><verAplic>SP_NFE_PL009</verAplic><chNFe>%s</chNFe>\
            <dhRecbto>2027-04-15T10:01:00-03:00</dhRecbto><nProt>135270000000001</nProt><digVal>AAAAAAAAAAAAAAAAAAAAAAAAAAA=</digVal>\
            <cStat>%s</cStat><xMotivo>%s</xMotivo></infProt></protNFe>""".formatted(key, code, reason);
    }

    private static String envelope(String service, String body) {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?><soap:Envelope xmlns:soap=\"http://www.w3.org/2003/05/soap-envelope\"><soap:Body>"
            + "<nfeResultMsg xmlns=\"http://www.portalfiscal.inf.br/nfe/wsdl/" + service + "\">" + body
            + "</nfeResultMsg></soap:Body></soap:Envelope>";
    }

    @ParameterizedTest
    @EnumSource(AsksCertificate.class)
    void presentsCompanyCertificateAndReadsProtocol(AsksCertificate when) throws Exception {
        var invoice = Invoices.transition(Environment.TEST, Invoices.company("9012345678"));
        String xml = Invoices.signed(invoice, company);

        var reply = sefaz(when, 200, authorized(invoice.key().value())).authorize(caller(), xml);

        assertThat(reply.outcome()).isEqualTo(Outcome.ACCEPTED);
        assertThat(reply.protocol()).isEqualTo("135270000000001");
        assertThat(reply.at()).isEqualTo("2027-04-15T10:01:00-03:00");
        assertThat(schema.validate(Message.AUTHORIZED_INVOICE, SefazMessages.authorizedInvoice(xml, reply.xml()))).isEmpty();

        var request = server.requests.take();
        assertThat(request.client()).contains("11222333000181");
        assertThat(request.head()).contains("POST /ws/AUTHORIZATION", "application/soap+xml; charset=utf-8",
            "action=\"http://www.portalfiscal.inf.br/nfe/wsdl/NFeAutorizacao4/nfeAutorizacaoLote\"");
        assertThat(request.body()).contains("<nfeDadosMsg xmlns=\"http://www.portalfiscal.inf.br/nfe/wsdl/NFeAutorizacao4\"><enviNFe",
            "<indSinc>1</indSinc>").contains(Xml.withoutProlog(xml));
    }

    /** Sem resposta clara não se sabe se a nota entrou: tem de virar "consulte", e o pedido sai uma vez só. */
    @ParameterizedTest
    @ValueSource(ints = {500, 503, 0, -1})
    void failureAndTimeoutBecomeUnavailableWithoutRetrying(int status) throws Exception {
        String xml = Invoices.signed(Invoices.transition(Environment.TEST, Invoices.company("9012345678")), company);
        var sefaz = sefaz(AsksCertificate.AT_START, status, "erro");
        assertThatThrownBy(() -> sefaz.authorize(caller(), xml)).isInstanceOf(SefazUnavailableException.class);
        server.requests.take();
        assertThat(server.requests.poll(300, java.util.concurrent.TimeUnit.MILLISECONDS)).as("segundo envio").isNull();
    }

    @Test
    void untrustedServerReceivesNothing() throws Exception {
        sefaz(AsksCertificate.AT_START, 200, authorized("0"));
        var strict = client(List.of());
        assertThatThrownBy(() -> strict.serviceStatus(caller())).isInstanceOf(SefazUnavailableException.class);
        assertThat(server.requests).isEmpty();
    }

    @Test
    void authorizationCodes() throws Exception {
        String xml = Invoices.signed(Invoices.transition(Environment.TEST, Invoices.company("9012345678")), company);
        assertThat(batchAnswer(xml, "225", "Rejeição: Falha no Schema XML").outcome()).isEqualTo(Outcome.REJECTED);
        assertThat(batchAnswer(xml, "103", "Lote recebido com sucesso").outcome()).isEqualTo(Outcome.ASK_AGAIN);
        assertThat(batchAnswer(xml, "204", "Duplicidade de NF-e").outcome()).isEqualTo(Outcome.ASK_AGAIN);
        assertThatThrownBy(() -> batchAnswer(xml, "108", "Serviço paralisado")).isInstanceOf(SefazUnavailableException.class);
    }

    private SefazGateway.Reply batchAnswer(String xml, String code, String reason) throws Exception {
        stop();
        return sefaz(AsksCertificate.AT_START, 200, envelope("NFeAutorizacao4", "<retEnviNFe xmlns=\"" + NS
            + "\" versao=\"4.00\"><tpAmb>2</tpAmb><cStat>" + code + "</cStat><xMotivo>" + reason + "</xMotivo></retEnviNFe>"))
            .authorize(caller(), xml);
    }

    @Test
    void queryReturnsAuthorizationAndEvents() throws Exception {
        var key = Invoices.transition(Environment.TEST, Invoices.company("9012345678")).key();
        String event = """
            <procEventoNFe versao="1.00"><evento versao="1.00"><infEvento><tpEvento>110111</tpEvento><nSeqEvento>9</nSeqEvento>\
            </infEvento></evento><retEvento versao="1.00"><infEvento><cStat>135</cStat><xMotivo>Evento registrado</xMotivo>\
            <tpEvento>110111</tpEvento><nSeqEvento>1</nSeqEvento><dhRegEvento>2027-04-15T11:00:00-03:00</dhRegEvento>\
            <nProt>135270000000002</nProt></infEvento></retEvento></procEventoNFe>""";
        var status = sefaz(AsksCertificate.AT_START, 200, envelope("NFeConsultaProtocolo4", "<retConsSitNFe xmlns=\"" + NS
            + "\" versao=\"4.00\"><cStat>101</cStat><xMotivo>Cancelamento homologado</xMotivo>"
            + protocol(key.value(), "100", "Autorizado") + event + "</retConsSitNFe>")).query(caller(), key);
        assertThat(status.authorization().outcome()).isEqualTo(Outcome.ACCEPTED);
        assertThat(status.events()).singleElement().satisfies(e -> {
            assertThat(e.type()).isEqualTo("110111");
            assertThat(e.sequence()).isEqualTo(1);
            assertThat(e.reply().protocol()).isEqualTo("135270000000002");
        });

        stop();
        var unknown = sefaz(AsksCertificate.AT_START, 200, envelope("NFeConsultaProtocolo4", "<retConsSitNFe xmlns=\"" + NS
            + "\" versao=\"4.00\"><cStat>217</cStat><xMotivo>NF-e não consta</xMotivo></retConsSitNFe>")).query(caller(), key);
        assertThat(unknown.authorization()).isNull();
        assertThat(unknown.events()).isEmpty();
    }

    @Test
    void duplicateEventAsksForAQuery() throws Exception {
        var sefaz = sefaz(AsksCertificate.AT_START, 200, envelope("NFeRecepcaoEvento4", "<retEnvEvento xmlns=\"" + NS
            + "\" versao=\"1.00\"><cStat>128</cStat><xMotivo>Lote processado</xMotivo><retEvento versao=\"1.00\"><infEvento>"
            + "<cStat>573</cStat><xMotivo>Duplicidade de evento</xMotivo></infEvento></retEvento></retEnvEvento>"));
        assertThat(sefaz.sendEvent(caller(), "<evento xmlns=\"" + NS + "\"/>").outcome()).isEqualTo(Outcome.ASK_AGAIN);
    }

    private record Request(String head, String body, String client) {
    }

    /** Status 0 fecha sem responder; -1 não responde. */
    private static final class Server implements AutoCloseable {

        final BlockingQueue<Request> requests = new LinkedBlockingQueue<>();
        private final SSLServerSocket socket;

        Server(AsksCertificate when, int status, String reply) throws Exception {
            var keys = KeyStore.getInstance("PKCS12");
            keys.load(null, null);
            keys.setKeyEntry("s", serverCertificate.privateKey(), new char[0], new X509Certificate[] {serverCertificate.certificate()});
            var keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            keyManagers.init(keys, new char[0]);
            var trust = KeyStore.getInstance("PKCS12");
            trust.load(null, null);
            trust.setCertificateEntry("c", company.certificate());
            var trustManagers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trustManagers.init(trust);
            var context = SSLContext.getInstance("TLSv1.2");
            context.init(keyManagers.getKeyManagers(), trustManagers.getTrustManagers(), null);
            socket = (SSLServerSocket) context.getServerSocketFactory().createServerSocket(0);
            socket.setNeedClientAuth(when == AsksCertificate.AT_START);
            Thread.ofVirtual().start(() -> {
                while (!socket.isClosed()) {
                    try (var client = (SSLSocket) socket.accept()) {
                        serve(client, when, status, reply);
                    } catch (IOException e) {
                        // conexão recusada pelo cliente ou servidor fechado: o teste confere pela fila
                    }
                }
            });
        }

        int port() {
            return socket.getLocalPort();
        }

        private void serve(SSLSocket client, AsksCertificate when, int status, String reply) throws IOException {
            InputStream in = client.getInputStream();
            var head = new ByteArrayOutputStream();
            while (!head.toString(StandardCharsets.UTF_8).endsWith("\r\n\r\n")) {
                int b = in.read();
                if (b < 0) {
                    return;
                }
                head.write(b);
            }
            String headers = head.toString(StandardCharsets.UTF_8);
            int length = Integer.parseInt(headers.replaceAll("(?is).*content-length: *(\\d+).*", "$1"));
            String body = new String(in.readNBytes(length), StandardCharsets.UTF_8);
            if (when == AsksCertificate.AFTER_REQUEST) {
                client.setNeedClientAuth(true);
                client.startHandshake();
                // No JSSE o novo aperto de mão só anda enquanto o servidor lê; não há mais dados a chegar.
                client.setSoTimeout(500);
                try {
                    in.read();
                } catch (SocketTimeoutException e) {
                    client.setSoTimeout(0);
                }
            }
            requests.add(new Request(headers, body, peer(client)));
            if (status == 0) {
                return;
            }
            if (status < 0) {
                try {
                    Thread.sleep(3000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return;
            }
            byte[] content = reply.getBytes(StandardCharsets.UTF_8);
            client.getOutputStream().write(("HTTP/1.1 " + status + " X\r\nContent-Type: application/soap+xml\r\nContent-Length: "
                + content.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            client.getOutputStream().write(content);
            client.getOutputStream().flush();
        }

        private static String peer(SSLSocket client) {
            try {
                return ((X509Certificate) client.getSession().getPeerCertificates()[0]).getSubjectX500Principal().getName();
            } catch (SSLPeerUnverifiedException e) {
                return "";
            }
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }
}
