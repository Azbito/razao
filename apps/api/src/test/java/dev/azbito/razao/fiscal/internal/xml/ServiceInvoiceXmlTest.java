package dev.azbito.razao.fiscal.internal.xml;

import static dev.azbito.razao.invoicing.internal.nfse.Declarations.issued;
import static dev.azbito.razao.invoicing.internal.nfse.Declarations.regular;
import static dev.azbito.razao.invoicing.internal.nfse.Declarations.sefin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.function.UnaryOperator;

import dev.azbito.razao.fiscal.internal.xml.InvoiceXml.ImportedInvoice;
import dev.azbito.razao.invoicing.internal.nfe.Xml;
import dev.azbito.razao.invoicing.internal.nfse.Declarations;
import dev.azbito.razao.platform.errors.BusinessRuleException;

import org.junit.jupiter.api.Test;

/** A NFS-e que chega de fora: a do simulador, mudada e assinada de novo para cada caso. */
class ServiceInvoiceXmlTest {

    /** Nota de produção com a mudança pedida, assinada depois dela. */
    private static ImportedInvoice read(UnaryOperator<String> change) {
        String xml = change.apply(issued(sefin(), regular()).replace("<tpAmb>2</tpAmb>", "<tpAmb>1</tpAmb>"));
        var document = Xml.read(xml.replaceAll("(?s)<(\\w+:)?Signature .*?</(\\w+:)?Signature>", ""));
        Declarations.SIGNER.sign(document, "infNFSe", Declarations.CERTIFICATE);
        return (ImportedInvoice) InvoiceXml.read(Xml.read(Xml.write(document)));
    }

    @Test
    void readsTheInvoiceOfARegularProvider() {
        var invoice = read(x -> x);
        assertThat(invoice.model()).isEqualTo("91");
        assertThat(invoice.key()).hasSize(50);
        assertThat(invoice.competence()).isEqualTo(LocalDate.of(2027, 4, 14));
        assertThat(invoice.issuerSimplified()).isFalse();
        assertThat(invoice.issuer().taxId()).isEqualTo("11222333000181");
        assertThat(invoice.recipient().name()).isEqualTo("Atacado Curitiba LTDA");
        assertThat(invoice.totals().invoice()).isEqualByComparingTo("10000.00");
        assertThat(invoice.totals().iss()).isEqualByComparingTo("500.00");
        assertThat(invoice.totals().issWithheld()).isZero();
        var item = invoice.items().getFirst();
        assertThat(item.cbs().amount()).isEqualByComparingTo("988.00");
        assertThat(item.base()).isEqualByComparingTo("9500.00");
        assertThat(item.serviceListCode()).isEqualTo("010101");
    }

    /** O prestador do Simples pagou menos do que a alíquota cheia: sem os valores dele na nota, crédito nenhum. */
    @Test
    void aSimplesProviderGivesOnlyTheCreditWrittenInTheInvoice() {
        UnaryOperator<String> simplified = x -> x.replace("<opSimpNac>1</opSimpNac>", "<opSimpNac>3</opSimpNac><regApTribSN>1</regApTribSN>");
        var without = read(simplified);
        assertThat(without.issuerSimplified()).isTrue();
        assertThat(without.items().getFirst().cbs().amount()).isZero();
        assertThat(without.items().getFirst().ibsState().amount()).isZero();

        var with = read(x -> simplified.apply(x).replace("</totCIBS>",
            "<gTribSN><pIBSSN>0.05</pIBSSN><vIBSSN>5.00</vIBSSN><pCBSSN>0.90</pCBSSN><vCBSSN>90.00</vCBSSN></gTribSN></totCIBS>"));
        assertThat(with.items().getFirst().cbs().amount()).isEqualByComparingTo("90.00");
        assertThat(with.items().getFirst().ibsState().amount()).isEqualByComparingTo("5.00");
        assertThat(with.items().getFirst().ibsCity().amount()).isZero();
    }

    /** Alguns municípios deixam o cliente emitir: quem prestou está na declaração, e não em quem emitiu. */
    @Test
    void theProviderIsNotAlwaysTheIssuer() {
        var invoice = read(x -> x.replace("<tpEmit>1</tpEmit>", "<tpEmit>2</tpEmit>")
            .replaceFirst("(<emit><CNPJ>)\\d{14}", "$111444777000161"));
        assertThat(invoice.issuer().taxId()).isEqualTo("11222333000181");
    }

    @Test
    void refusesWhatIsNotANationalInvoice() {
        assertThatThrownBy(() -> InvoiceXml.read(Xml.read("<NFSe xmlns=\"http://www.sped.fazenda.gov.br/nfse\"/>")))
            .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> InvoiceXml.read(Xml.read("<CompNfse xmlns=\"http://www.abrasf.org.br/nfse.xsd\"/>")))
            .isInstanceOf(BusinessRuleException.class);
        String altered = issued(sefin(), regular()).replace("<tpAmb>2</tpAmb>", "<tpAmb>1</tpAmb>");
        assertThatThrownBy(() -> InvoiceXml.read(Xml.read(altered))).as("mudada depois de assinada").isInstanceOf(BusinessRuleException.class);
    }
}
