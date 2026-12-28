package dev.azbito.razao.invoicing.internal.nfse;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;

import dev.azbito.razao.invoicing.internal.nfe.DigitalCertificate;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.invoicing.internal.nfe.SchemaValidator;
import dev.azbito.razao.invoicing.internal.nfe.Xml;
import dev.azbito.razao.invoicing.internal.nfe.XmlSigner;
import dev.azbito.razao.invoicing.internal.nfse.ServiceDeclaration.Address;
import dev.azbito.razao.invoicing.internal.nfse.ServiceDeclaration.Amounts;
import dev.azbito.razao.invoicing.internal.nfse.ServiceDeclaration.ApproximateTaxes;
import dev.azbito.razao.invoicing.internal.nfse.ServiceDeclaration.Customer;
import dev.azbito.razao.invoicing.internal.nfse.ServiceDeclaration.Provider;
import dev.azbito.razao.invoicing.internal.nfse.ServiceDeclaration.Regime;
import dev.azbito.razao.invoicing.internal.nfse.ServiceDeclaration.Service;
import dev.azbito.razao.invoicing.internal.nfse.ServiceInvoiceGateway.Caller;
import dev.azbito.razao.invoicing.internal.nfse.ServiceInvoiceGateway.Reply;

/** Declarações de exemplo e o simulador, para os testes sem Spring. */
public final class Declarations {

    static final OffsetDateTime APRIL_15 = OffsetDateTime.parse("2027-04-15T10:00:00-03:00");
    static final SchemaValidator SCHEMA = new SchemaValidator();
    public static final XmlSigner SIGNER = new XmlSigner();
    static final DeclarationXml XML = new DeclarationXml("razao-teste");
    public static final DigitalCertificate CERTIFICATE = certificate();
    static final Caller CALLER = new Caller(Environment.TEST, CERTIFICATE, "Escritório Modelo de Software LTDA");

    private Declarations() {
    }

    public static SimulatedSefin sefin() {
        return new SimulatedSefin(SCHEMA, SIGNER, CERTIFICATE, Clock.fixed(APRIL_15.toInstant(), ZoneId.of("UTC")), false);
    }

    /** R$ 10.000,00 de desenvolvimento de sistemas, prestado em Tatuí para um cliente de Curitiba. */
    public static ServiceDeclaration regular() {
        return with(Regime.REGULAR, amounts("10000.00", "0.00", false, null));
    }

    static ServiceDeclaration with(Regime regime, Amounts amounts) {
        return with(regime, amounts, "Desenvolvimento de sistema de gestão, etapa 2 de 4 — março de 2027", null);
    }

    static ServiceDeclaration with(Regime regime, Amounts amounts, String description, String additional) {
        boolean regular = regime == Regime.REGULAR;
        return new ServiceDeclaration(Environment.TEST, APRIL_15, LocalDate.of(2027, 4, 14), 1, 42, 3554003,
            new Provider("11222333000181", null, regime),
            new Customer("11444777000161", null, "Atacado Curitiba LTDA",
                new Address(4106902, "80010000", "Av. Sete de Setembro", "200", "Sala 5", "Centro"), "4133334444", "fiscal@example.com"),
            3554003,
            new Service("010101", null, "115021000", description, "100301", "000", "000001"),
            new Amounts(amounts.amount(), amounts.discount(), amounts.issWithheld(), amounts.issRate(), amounts.contributions(),
                amounts.socialSecurity(), amounts.incomeTax(),
                regular ? new ApproximateTaxes(new BigDecimal("988.00"), new BigDecimal("4.75"), new BigDecimal("504.75")) : null,
                regime == Regime.SIMPLIFIED ? new BigDecimal("11.20") : null),
            additional);
    }

    static Amounts amounts(String amount, String discount, boolean issWithheld, String issRate, String... withheld) {
        return new Amounts(new BigDecimal(amount), new BigDecimal(discount), issWithheld, issRate == null ? null : new BigDecimal(issRate),
            value(withheld, 0), value(withheld, 1), value(withheld, 2), null, null);
    }

    private static BigDecimal value(String[] values, int index) {
        return index < values.length ? new BigDecimal(values[index]) : BigDecimal.ZERO;
    }

    static String signed(ServiceDeclaration declaration) {
        var document = XML.declaration(declaration);
        SIGNER.sign(document, DeclarationXml.DECLARATION, CERTIFICATE);
        return Xml.write(document);
    }

    public static String issued(SimulatedSefin sefin, ServiceDeclaration declaration) {
        Reply reply = sefin.issue(CALLER, signed(declaration));
        if (reply instanceof Reply.Accepted(String xml)) {
            return xml;
        }
        throw new AssertionError("Recusada: " + reply);
    }

    static String signedCancellation(String accessKey, String reason) {
        var document = XML.cancellation(Environment.TEST, accessKey, "11222333000181", "2", reason, APRIL_15);
        SIGNER.sign(document, DeclarationXml.CANCELLATION_REQUEST, CERTIFICATE);
        return Xml.write(document);
    }

    private static DigitalCertificate certificate() {
        try (InputStream in = Declarations.class.getClassLoader().getResourceAsStream("nfe/dev-certificate.p12")) {
            return DigitalCertificate.load(in.readAllBytes(), "razao-dev".toCharArray());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
