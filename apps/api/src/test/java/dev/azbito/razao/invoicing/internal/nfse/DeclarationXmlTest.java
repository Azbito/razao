package dev.azbito.razao.invoicing.internal.nfse;

import static dev.azbito.razao.invoicing.internal.nfse.Declarations.CALLER;
import static dev.azbito.razao.invoicing.internal.nfse.Declarations.SCHEMA;
import static dev.azbito.razao.invoicing.internal.nfse.Declarations.XML;
import static dev.azbito.razao.invoicing.internal.nfse.Declarations.amounts;
import static dev.azbito.razao.invoicing.internal.nfse.Declarations.issued;
import static dev.azbito.razao.invoicing.internal.nfse.Declarations.regular;
import static dev.azbito.razao.invoicing.internal.nfse.Declarations.sefin;
import static dev.azbito.razao.invoicing.internal.nfse.Declarations.signed;
import static dev.azbito.razao.invoicing.internal.nfse.Declarations.signedCancellation;
import static dev.azbito.razao.invoicing.internal.nfse.Declarations.with;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.stream.Stream;

import dev.azbito.razao.invoicing.internal.nfe.SchemaValidator.Message;
import dev.azbito.razao.invoicing.internal.nfe.Xml;
import dev.azbito.razao.invoicing.internal.nfse.ServiceDeclaration.Regime;
import dev.azbito.razao.invoicing.internal.nfse.ServiceInvoiceGateway.Reply;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.w3c.dom.Element;

/** O XML da DPS e do cancelamento contra os XSD oficiais, e o que o simulador responde. */
class DeclarationXmlTest {

    private static Element inf(ServiceDeclaration declaration) {
        return ServiceXml.element(XML.declaration(declaration).getDocumentElement(), "infDPS");
    }

    static Stream<Arguments> declarations() {
        return Stream.of(
            Arguments.of("regime regular", regular()),
            Arguments.of("com desconto, ISS e tributos federais retidos",
                with(Regime.REGULAR, amounts("10000.00", "500.00", true, "3.00", "441.75", "1045.00", "142.50"))),
            Arguments.of("Simples", with(Regime.SIMPLIFIED, amounts("10000.00", "0.00", false, null))),
            Arguments.of("Simples com ISS retido", with(Regime.SIMPLIFIED, amounts("10000.00", "0.00", true, "2.79"))),
            Arguments.of("MEI", with(Regime.MICRO_ENTREPRENEUR, amounts("150.00", "0.00", false, null))),
            Arguments.of("texto com quebra de linha, aspas e símbolos",
                with(Regime.REGULAR, amounts("0.01", "0.00", false, null), "Consultoria\n“fase 1” – 10 h • R$ 5 <teste> & 'fim' €", "Pedido nº 7\n\tObrigado")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("declarations")
    void followsTheOfficialLayout(String name, ServiceDeclaration declaration) {
        String xml = signed(declaration);
        assertThat(SCHEMA.validate(Message.SERVICE_DECLARATION, xml)).isEmpty();
        // O simulador valida a própria resposta com o XSD da NFS-e.
        assertThat(IssuedServiceInvoice.read(issued(sefin(), declaration)).declarationId()).isEqualTo(declaration.id());
    }

    @Test
    void identifiesTheDeclaration() {
        assertThat(regular().id()).isEqualTo("DPS" + "3554003" + "2" + "11222333000181" + "00001" + "000000000000042").hasSize(45);
        assertThat(inf(regular()).getAttribute("Id")).isEqualTo(regular().id());
    }

    /** O sistema nacional recusa a alíquota que o município já informou (E0617) e a do MEI (E0600). */
    @Test
    void sendsTheIssRateOnlyWhenAsked() {
        assertThat(ServiceXml.text(inf(regular()), "valores", "trib", "tribMun", "pAliq")).isNull();
        var withheld = inf(with(Regime.SIMPLIFIED, amounts("10000.00", "0.00", true, "2.79")));
        assertThat(ServiceXml.text(withheld, "valores", "trib", "tribMun", "pAliq")).isEqualTo("2.79");
        assertThat(ServiceXml.text(withheld, "valores", "trib", "tribMun", "tpRetISSQN")).isEqualTo("2");
    }

    @Test
    void neverSendsTheProviderNameNorAddress() {
        Element provider = ServiceXml.element(inf(regular()), "prest");
        assertThat(ServiceXml.element(provider, "xNome")).isNull();
        assertThat(ServiceXml.element(provider, "end")).isNull();
        assertThat(ServiceXml.element(provider, "IM")).isNull();
    }

    /** ISS de 5% sobre o valor com desconto; CBS e IBS sobre o que sobra do ISS; retenções fora do líquido. */
    @Test
    void theSimulatorCalculatesLikeTheNationalSystem() {
        var invoice = IssuedServiceInvoice.read(issued(sefin(),
            with(Regime.REGULAR, amounts("10000.00", "500.00", true, null, "441.75", "1045.00", "142.50"))));
        assertThat(invoice.iss()).isEqualByComparingTo("475.00");
        assertThat(invoice.withheld()).isEqualByComparingTo("2104.25");
        assertThat(invoice.netAmount()).isEqualByComparingTo("7395.75");
        assertThat(invoice.cbs()).isEqualByComparingTo("938.60"); // 10,4% de 9.025,00
        assertThat(invoice.ibs()).isEqualByComparingTo("9.02");   // 0,05% + 0,05%, cada um arredondado
        assertThat(invoice.accessKey()).hasSize(50);
        assertThat(Character.getNumericValue(invoice.accessKey().charAt(49)))
            .isEqualTo(SimulatedSefin.checkDigit(invoice.accessKey().substring(0, 49)));
    }

    @Test
    void theSimplesHighlightsOnlyTheWithheldIss() {
        var plain = IssuedServiceInvoice.read(issued(sefin(), with(Regime.SIMPLIFIED, amounts("1000.00", "0.00", false, null))));
        assertThat(plain.iss()).isZero();
        assertThat(plain.cbs()).isZero();
        assertThat(plain.netAmount()).isEqualByComparingTo("1000.00");
        var withheld = IssuedServiceInvoice.read(issued(sefin(), with(Regime.SIMPLIFIED, amounts("1000.00", "0.00", true, "2.79"))));
        assertThat(withheld.iss()).isEqualByComparingTo("27.90");
        assertThat(withheld.netAmount()).isEqualByComparingTo("972.10");
    }

    @Test
    void refusesWhatTheNationalSystemRefuses() {
        var sefin = sefin();
        String xml = signed(regular());
        assertThat(sefin.issue(CALLER, xml.replace("<vServ>10000.00", "<vServ>1000.00")))
            .isInstanceOfSatisfying(Reply.Refused.class, r -> assertThat(r.code()).isEqualTo("E0714"));
        assertThat(sefin.issue(CALLER, xml.replace("<nDPS>42", "<nDPS>042")))
            .isInstanceOfSatisfying(Reply.Refused.class, r -> assertThat(r.code()).isEqualTo("E1235"));
        assertThat(sefin.issue(CALLER, xml)).isInstanceOf(Reply.Accepted.class);
        assertThat(sefin.issue(CALLER, xml)).isInstanceOfSatisfying(Reply.AlreadyReceived.class, r -> assertThat(r.code()).isEqualTo("E0014"));
        assertThat(sefin.find(CALLER, regular().id())).isPresent();
    }

    @Test
    void cancels() {
        var sefin = sefin();
        String key = IssuedServiceInvoice.read(issued(sefin, regular())).accessKey();
        String request = signedCancellation(key, "Serviço não chegou a ser prestado");
        assertThat(SCHEMA.validate(Message.SERVICE_EVENT_REQUEST, request)).isEmpty();
        assertThat(sefin.findCancellation(CALLER, key)).isEmpty();
        assertThat(sefin.cancel(CALLER, key, request)).isInstanceOfSatisfying(Reply.Accepted.class, r -> {
            assertThat(SCHEMA.validate(Message.SERVICE_EVENT, r.xml())).isEmpty();
            assertThat(IssuedServiceInvoice.cancelledAt(r.xml(), key)).isEqualTo(Declarations.APRIL_15);
        });
        assertThat(sefin.cancel(CALLER, key, request)).isInstanceOf(Reply.AlreadyReceived.class);
        assertThat(sefin.findCancellation(CALLER, key)).isPresent();
    }

    /** Medicina e afins: 60% de redução da CBS e do IBS. */
    @Test
    void reducesTheRates() {
        var d = regular();
        var health = new ServiceDeclaration(d.environment(), d.issuedAt(), d.competence(), d.series(), d.number(), d.cityCode(), d.provider(),
            d.customer(), d.placeCityCode(), new ServiceDeclaration.Service("040101", null, "123011300", "Consulta", "030101", "200", "200029"),
            d.amounts(), null);
        assertThat(IssuedServiceInvoice.read(issued(sefin(), health)).cbs()).isEqualByComparingTo(new BigDecimal("395.20")); // 4,16% de 9.500
    }
}
