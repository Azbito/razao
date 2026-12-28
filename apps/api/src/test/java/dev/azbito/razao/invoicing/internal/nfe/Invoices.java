package dev.azbito.razao.invoicing.internal.nfe;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;

import dev.azbito.razao.fiscal.AccessKey;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Address;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Contribution;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.IbsCbs;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Icms;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.InterstateShare;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Issuer;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Item;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Portion;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Recipient;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.TaxLayout;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.TaxRegime;

/** Notas prontas para virar XML, uma por situação que o leiaute trata de um jeito. */
final class Invoices {

    static final OffsetDateTime ISSUED = OffsetDateTime.parse("2027-04-15T10:00:00-03:00");
    static final Contribution NO_CONTRIBUTION = new Contribution("49", null, null, null);
    private static final BigDecimal VALUE = new BigDecimal("1200.00");

    private Invoices() {
    }

    static BigDecimal n(String value) {
        return new BigDecimal(value);
    }

    /** Venda de SP para o PR, regime regular, no período de teste. Cesta básica: redução de 60%. */
    static PreparedInvoice transition(Environment environment, Recipient to) {
        return invoice(environment, TaxRegime.REGULAR, TaxLayout.TRANSITION, to, 42,
            item(new Icms(0, "00", VALUE, null, n("12"), n("144.00"), null, null, null), null, null, reduced()));
    }

    static PreparedInvoice invoice(Environment environment, TaxRegime regime, TaxLayout layout, Recipient to, int number, Item... items) {
        var key = AccessKey.generate(35, YearMonth.from(ISSUED), "12ABC34501DE35", 55, 1, number, 1, 12345678);
        var from = new Issuer("12ABC34501DE35", "Mercadinho Tatuí LTDA",
            new Address("Rua XV de Novembro", "100", null, "Centro", 3554003, "Tatuí", "SP", "18270000"), "123456789012", regime);
        return new PreparedInvoice(key, 12345678, 1, number, "Venda de mercadoria", ISSUED, environment, 1, !to.taxpayer(), 9,
            from, to, List.of(items), 9, "15", "Emitida pelo Razão", layout);
    }

    static Item item(Icms icms, String activity, InterstateShare share, IbsCbs reform) {
        var contribution = icms.taxSituation().length() == 3 ? NO_CONTRIBUTION
            : new Contribution("01", VALUE.subtract(n("144")), n("0.65"), n("6.86"));
        return new Item(1, "ARZ-01", "Arroz tipo 1 5kg", "10063021", null, null, "6102", "UN", n("2"), n("600"), VALUE, activity,
            icms, contribution, contribution, share, reform);
    }

    static Recipient company(String stateRegistration) {
        return new Recipient("11222333000181", null, "Cliente Curitiba", curitiba(), stateRegistration, null);
    }

    static Recipient person(String personTaxId) {
        return new Recipient(null, personTaxId, "Maria José", curitiba(), null, "maria@example.com");
    }

    private static Address curitiba() {
        return new Address("Av. Sete de Setembro", "200", "Sala 3", "Centro", 4106902, "Curitiba", "PR", "80010000");
    }

    static IbsCbs reduced() {
        return new IbsCbs("200", "200003", VALUE,
            new Portion(n("0.10"), n("60"), n("0.04"), n("0.48")),
            new Portion(BigDecimal.ZERO, null, BigDecimal.ZERO, n("0.00")),
            new Portion(n("0.90"), n("60"), n("0.36"), n("4.32")));
    }

    static IbsCbs full(String base, String cbs, String state, String city) {
        return new IbsCbs("000", "000001", n(base), new Portion(n("0.05"), null, n("0.05"), n(state)),
            new Portion(n("0.05"), null, n("0.05"), n(city)), new Portion(n("10.4"), null, n("10.4"), n(cbs)));
    }

    static IbsCbs none() {
        var zero = new Portion(BigDecimal.ZERO, null, BigDecimal.ZERO, n("0.00"));
        return new IbsCbs("410", "410999", n("0.00"), zero, zero, zero);
    }

    static String signed(PreparedInvoice invoice, DigitalCertificate certificate) {
        var doc = new InvoiceXmlBuilder("razao-teste", null).build(invoice);
        new XmlSigner().sign(doc, certificate);
        return Xml.write(doc);
    }
}
