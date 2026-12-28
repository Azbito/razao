package dev.azbito.razao.invoicing.internal.nfe;

import static dev.azbito.razao.invoicing.internal.nfe.Invoices.company;
import static dev.azbito.razao.invoicing.internal.nfe.Invoices.invoice;
import static dev.azbito.razao.invoicing.internal.nfe.Invoices.item;
import static dev.azbito.razao.invoicing.internal.nfe.Invoices.n;
import static dev.azbito.razao.invoicing.internal.nfe.Invoices.person;
import static dev.azbito.razao.invoicing.internal.nfe.Invoices.transition;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.stream.Stream;

import dev.azbito.razao.companies.TaxId;
import dev.azbito.razao.fiscal.AccessKey;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Icms;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.InterstateShare;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.TaxLayout;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.TaxRegime;
import dev.azbito.razao.invoicing.internal.nfe.SchemaValidator.Message;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway.Caller;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway.Outcome;
import dev.azbito.razao.invoicing.internal.nfe.SefazMessages.Event;
import dev.azbito.razao.invoicing.internal.nfe.SefazMessages.EventType;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * XML da NF-e e dos eventos contra os XSD oficiais, assinatura e regras da SEFAZ simulada.
 * Sem Spring: as classes de NF-e são Java puro.
 */
class InvoiceXmlTest {

    private static DigitalCertificate certificate;
    private static SchemaValidator schema;

    private final Clock clock = Clock.fixed(Invoices.ISSUED.plusMinutes(1).toInstant(), ZoneOffset.UTC);
    private final SimulatedSefaz sefaz = new SimulatedSefaz(schema, clock, false);

    @BeforeAll
    static void load() throws IOException {
        try (var in = InvoiceXmlTest.class.getResourceAsStream("/nfe/dev-certificate.p12")) {
            certificate = DigitalCertificate.load(in.readAllBytes(), "razao-dev".toCharArray());
        }
        schema = new SchemaValidator();
    }

    private static Caller caller(Environment environment) {
        return new Caller("SP", environment, certificate);
    }

    private SefazGateway.Reply authorize(String xml) {
        return sefaz.authorize(caller(Environment.TEST), xml);
    }

    private static String valid(PreparedInvoice invoice) {
        String xml = Invoices.signed(invoice, certificate);
        assertThat(schema.validateInvoice(xml)).as(xml).isEmpty();
        return xml;
    }

    @Test
    void checkDigitMatchesTheManualExample() {
        assertThat(AccessKey.checkDigit("5206043300991100250655012000000780026730161")).isEqualTo(5);
    }

    @Test
    void accessKeyAcceptsAlphanumericTaxIdAndRefusesWrongCheckDigit() {
        var key = AccessKey.generate(35, YearMonth.of(2026, 11), "12ABC34501DE35", 55, 1, 42, 1, 12345678);
        assertThat(key.value()).hasSize(44).startsWith("352611" + "12ABC34501DE35");
        String wrong = key.value().substring(0, 43) + ((key.checkDigit() + 1) % 10);
        assertThatThrownBy(() -> new AccessKey(wrong)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testPeriodInvoiceShowsPisCofinsAndCbsOutsideTheTotal() {
        String xml = valid(transition(Environment.TEST, company("9012345678")));
        assertThat(xml).doesNotContain("\n", "<vNFTot>", "<vItem>")
            .contains("<CFOP>6102</CFOP>", "<CRT>3</CRT>", "<pICMS>12.00</pICMS>", "<gRed><pRedAliq>60.00</pRedAliq>",
                "<xNome>" + InvoiceXmlBuilder.TEST_RECIPIENT_NAME + "</xNome>", "<vIBS>0.48</vIBS>", "<vNF>1200.00</vNF>",
                "<PIS><PISAliq>", "<xMun>Tatuí</xMun>");
    }

    @Test
    void fromMarchReformTaxesAddToTheTotal() {
        var icms = new Icms(0, "00", n("1200.00"), null, n("12"), n("144.00"), null, null, null);
        var share = new InterstateShare(n("1200.00"), n("19.5"), n("12"), n("90.00"), n("2"), n("24.00"));
        var invoice = invoice(Environment.TEST, TaxRegime.REGULAR, TaxLayout.REGULAR, person("52998224725"), 42,
            item(icms, null, share, Invoices.full("942.00", "97.97", "0.47", "0.47")));
        String xml = valid(invoice);
        assertThat(xml).doesNotContain("<PIS>", "<COFINS>")
            .contains("<vItem>1298.91</vItem>", "<vNF>1200.00</vNF>", "<vNFTot>1298.91</vNFTot>", "<vPag>1298.91</vPag>",
                "<indFinal>1</indFinal>", "<indIEDest>9</indIEDest>",
                "<ICMSUFDest><vBCUFDest>1200.00</vBCUFDest><vBCFCPUFDest>1200.00</vBCFCPUFDest><pFCPUFDest>2.00</pFCPUFDest>"
                    + "<pICMSUFDest>19.50</pICMSUFDest><pICMSInter>12.00</pICMSInter><pICMSInterPart>100.00</pICMSInterPart>"
                    + "<vFCPUFDest>24.00</vFCPUFDest><vICMSUFDest>90.00</vICMSUFDest>",
                "<vPIS>0.00</vPIS>");
        assertThat(invoice.amounts().icms()).isEqualByComparingTo("258.00");
        assertThat(invoice.amounts().pis()).isZero();
    }

    @Test
    void simplifiedShowsEffectiveRatesAndDoesNotAddToTheTotal() {
        var icms = new Icms(0, "101", null, null, null, null, null, n("1.25"), n("15.00"));
        var invoice = invoice(Environment.TEST, TaxRegime.SIMPLIFIED, TaxLayout.SIMPLIFIED, company("ISENTO"), 42,
            item(icms, "01", null, Invoices.full("1200.00", "9.24", "0.60", "0.00")));
        String xml = valid(invoice);
        assertThat(xml).doesNotContain("<gIBSCBS>", "<vNFTot>", "<PIS>")
            .contains("<CRT>1</CRT>", "<CSOSN>101</CSOSN><pCredSN>1.25</pCredSN><vCredICMSSN>15.00</vCredICMSSN>",
                "<cAtivSN>01</cAtivSN>", "<vCBSSN>9.24</vCBSSN>", "<vIBSSN>0.60</vIBSSN>", "<vPag>1200.00</vPag>",
                "<indIEDest>2</indIEDest>");
        assertThat(invoice.payable()).isEqualByComparingTo("1200.00");
    }

    @Test
    void simplifiedBeforeMarchAndMicroEntrepreneurHaveNoReformGroup() {
        var icms = Icms.withoutTax(0, "102", null);
        assertThat(valid(invoice(Environment.TEST, TaxRegime.SIMPLIFIED, TaxLayout.LEGACY, company(null), 42,
            item(icms, null, null, null)))).contains("<PISOutr><CST>49</CST>").doesNotContain("IBSCBS");
        assertThat(valid(invoice(Environment.TEST, TaxRegime.MICRO_ENTREPRENEUR, TaxLayout.MICRO_ENTREPRENEUR, company(null), 42,
            item(icms, null, null, null)))).contains("<CRT>4</CRT>").doesNotContain("IBSCBS", "<PIS>");
    }

    /** Cada CST e CSOSN que o perfil aceita tem o grupo certo no leiaute. */
    @ParameterizedTest
    @ValueSource(strings = {"20", "40", "41", "50", "60", "102", "103", "300", "400", "500", "900"})
    void everyIcmsSituationPassesTheLayout(String code) {
        boolean simplified = code.length() == 3;
        var icms = "20".equals(code)
            ? new Icms(0, code, n("800.00"), n("33.3333"), n("12"), n("96.00"), "SP123456", null, null)
            : Icms.withoutTax(0, code, null);
        valid(invoice(Environment.TEST, simplified ? TaxRegime.SIMPLIFIED : TaxRegime.REGULAR,
            simplified ? TaxLayout.SIMPLIFIED : TaxLayout.REGULAR, company("9012345678"), 42,
            item(icms, simplified ? "01" : null, null, Invoices.none())));
    }

    @Test
    void technicalContactAndForbiddenCharacters() {
        var invoice = transition(Environment.TEST, company("9012345678"));
        var odd = new PreparedInvoice(invoice.key(), invoice.randomCode(), 1, 42, "  Venda   de\tmercadoria ", invoice.issuedAt(),
            Environment.TEST, 1, true, 2, invoice.issuer(), invoice.recipient(), invoice.items(), 9, "17",
            "Entrega até “sexta” – combinado 🚚\nobrigado", invoice.taxLayout());
        var doc = new InvoiceXmlBuilder("razao-teste", new InvoiceXmlBuilder.TechnicalContact("11222333000181", "Suporte", "suporte@example.com",
            "1533334444")).build(odd);
        new XmlSigner().sign(doc, certificate);
        String xml = Xml.write(doc);
        assertThat(schema.validateInvoice(xml)).as(xml).isEmpty();
        assertThat(xml).contains("<natOp>Venda de mercadoria</natOp>", "<infRespTec>", "<indIntermed>0</indIntermed>",
            "<card><tpIntegra>2</tpIntegra></card>");
    }

    @Test
    void authorizedComesWithProtocolAndValidXml() {
        String xml = valid(transition(Environment.TEST, company("9012345678")));
        var reply = authorize(xml);
        assertThat(reply.outcome()).as(reply.reason()).isEqualTo(Outcome.ACCEPTED);
        assertThat(reply.code()).isEqualTo("100");
        assertThat(reply.protocol()).matches("135\\d{12}");
        String proc = SefazMessages.authorizedInvoice(xml, reply.xml());
        assertThat(schema.validate(Message.AUTHORIZED_INVOICE, proc)).isEmpty();
        assertThat(proc).as("a nota assinada entra sem mudar um byte").contains(Xml.withoutProlog(xml));
    }

    @Test
    void xmlChangedAfterSigningIsRejected() {
        String xml = valid(transition(Environment.TEST, company("9012345678")));
        assertThat(authorize(xml.replace("<vProd>1200.00</vProd>", "<vProd>1300.00</vProd>")).code()).isEqualTo("297");
    }

    @Test
    void rejectionsUseOfficialCodes() {
        assertThat(authorize(valid(transition(Environment.PRODUCTION, company("9012345678")))).code()).isEqualTo("252");
        assertThat(authorize(valid(transition(Environment.TEST, person("12345678900")))).code()).isEqualTo("237");
        assertThat(authorize(valid(transition(Environment.TEST, person("52998224725")))).code())
            .as("não contribuinte de outro estado sem DIFAL").isEqualTo("694");
        assertThat(authorize("<NFe xmlns=\"" + InvoiceXmlBuilder.NS + "\"/>").code()).isEqualTo("225");
    }

    @Test
    void resendAsksForAQueryAndAnotherInvoiceWithTheNumberIsDuplicate() {
        var first = transition(Environment.TEST, company("9012345678"));
        String xml = valid(first);
        assertThat(authorize(xml).outcome()).isEqualTo(Outcome.ACCEPTED);
        assertThat(authorize(xml).outcome()).isEqualTo(Outcome.ASK_AGAIN);
        assertThat(sefaz.query(caller(Environment.TEST), first.key()).authorization().code()).isEqualTo("100");

        var otherKey = AccessKey.generate(35, YearMonth.from(Invoices.ISSUED), "12ABC34501DE35", 55, 1, 42, 1, 87654321);
        var other = new PreparedInvoice(otherKey, 87654321, 1, 42, first.operationDescription(), first.issuedAt(), first.environment(), 1, false, 9,
            first.issuer(), first.recipient(), first.items(), 9, "15", "", first.taxLayout());
        assertThat(authorize(valid(other)).code()).isEqualTo("539");
        assertThat(sefaz.query(caller(Environment.TEST), otherKey).authorization()).isNull();
    }

    @Test
    void cancellationAndCorrectionFollowTheOfficialLayout() {
        // A chave com letra ainda não cabe no XSD dos eventos (só dígitos): aqui o emitente é numérico.
        var key = AccessKey.generate(35, YearMonth.from(Invoices.ISSUED), "11222333000181", 55, 1, 42, 1, 12345678);
        var at = Invoices.ISSUED.plusHours(1);
        String cancel = event(new Event(EventType.CANCELLATION, 1, key, "11222333000181", Environment.TEST, at, "135270000000001",
            "Cliente desistiu da compra"));
        assertThat(schema.validate(Message.CANCELLATION, cancel)).isEmpty();
        assertThat(schema.validate(Message.CANCELLATION_BATCH, SefazMessages.eventBatch(cancel))).isEmpty();
        String correction = event(new Event(EventType.CORRECTION, 2, key, "11222333000181", Environment.TEST, at, null,
            "Endereço de entrega: Rua das Flores, 10"));
        assertThat(schema.validate(Message.CORRECTION, correction)).isEmpty();
        assertThat(correction).contains("Id=\"ID110110" + key.value() + "02\"");
    }

    @Test
    void simulatedSefazRegistersEventsAndCancelsOnce() {
        var invoice = transition(Environment.TEST, company("9012345678"));
        var authorized = authorize(valid(invoice));
        var test = caller(Environment.TEST);
        String cancel = event(new Event(EventType.CANCELLATION, 1, invoice.key(), "12ABC34501DE35", Environment.TEST,
            Invoices.ISSUED.plusMinutes(1), authorized.protocol(), "Cliente desistiu da compra"));

        var reply = sefaz.sendEvent(test, cancel);
        assertThat(reply.code()).isEqualTo("135");
        assertThat(sefaz.sendEvent(test, cancel).outcome()).isEqualTo(Outcome.ASK_AGAIN);
        var status = sefaz.query(test, invoice.key());
        assertThat(status.code()).isEqualTo("101");
        assertThat(status.events()).singleElement().satisfies(e -> assertThat(e.reply().protocol()).isEqualTo(reply.protocol()));

        String late = event(new Event(EventType.CORRECTION, 1, invoice.key(), "12ABC34501DE35", Environment.TEST,
            Invoices.ISSUED.plusMinutes(1), null, "Texto da correção aqui"));
        assertThat(sefaz.sendEvent(test, late).code()).isEqualTo("580");
    }

    @Test
    void simulatedSefazRefusesCancellationAfter24Hours() {
        var invoice = transition(Environment.TEST, company("9012345678"));
        var movable = new Object() {
            Clock now = clock;
        };
        var sefaz = new SimulatedSefaz(schema, new Clock() {
            @Override
            public java.time.ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return movable.now.withZone(zone);
            }

            @Override
            public java.time.Instant instant() {
                return movable.now.instant();
            }
        }, false);
        var test = caller(Environment.TEST);
        var authorized = sefaz.authorize(test, valid(invoice));
        movable.now = Clock.offset(clock, Duration.ofHours(25));
        String cancel = event(new Event(EventType.CANCELLATION, 1, invoice.key(), "12ABC34501DE35", Environment.TEST,
            OffsetDateTime.now(movable.now), authorized.protocol(), "Cliente desistiu da compra"));
        assertThat(sefaz.sendEvent(test, cancel).code()).isEqualTo("501");
    }

    @Test
    void batchQueryAndStatusMessagesFollowTheLayout() {
        String xml = valid(transition(Environment.TEST, company("9012345678")));
        assertThat(schema.validate(Message.BATCH, SefazMessages.batch(xml))).isEmpty();
        var key = AccessKey.generate(35, YearMonth.from(Invoices.ISSUED), "11222333000181", 55, 1, 42, 1, 12345678);
        assertThat(schema.validate(Message.QUERY, SefazMessages.query(Environment.PRODUCTION, key))).isEmpty();
        assertThat(schema.validate(Message.STATUS, SefazMessages.status(caller(Environment.PRODUCTION)))).isEmpty();
    }

    @Test
    void everyStateHasEveryServiceInBothEnvironments() {
        var endpoints = new SefazEndpoints();
        var states = Stream.of("AC", "AL", "AM", "AP", "BA", "CE", "DF", "ES", "GO", "MA", "MG", "MS", "MT", "PA", "PB", "PE", "PI", "PR",
            "RJ", "RN", "RO", "RR", "RS", "SC", "SE", "SP", "TO");
        states.forEach(state -> {
            for (var environment : Environment.values()) {
                for (var service : SefazEndpoints.Service.values()) {
                    assertThat(endpoints.of(state, environment, service)).hasScheme("https");
                }
            }
        });
    }

    @Test
    void taxId() {
        assertThat(TaxId.validPersonTaxId("52998224725")).isTrue();
        assertThat(TaxId.validPersonTaxId("11111111111")).isFalse();
        assertThat(TaxId.validCompanyTaxId("12ABC34501DE35")).isTrue();
    }

    private static String event(Event event) {
        var doc = SefazMessages.event(event);
        new XmlSigner().sign(doc, "infEvento", certificate);
        return Xml.write(doc);
    }
}
