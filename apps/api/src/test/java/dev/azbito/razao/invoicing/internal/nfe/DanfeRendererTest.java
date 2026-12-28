package dev.azbito.razao.invoicing.internal.nfe;

import static dev.azbito.razao.invoicing.internal.nfe.Invoices.n;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.IntStream;

import dev.azbito.razao.invoicing.internal.nfe.DanfeRenderer.Mark;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Icms;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Item;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.TaxLayout;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.TaxRegime;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

class DanfeRendererTest {

    private static String text(byte[] pdf, int pages) throws IOException {
        try (var doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getNumberOfPages()).isEqualTo(pages);
            return new PDFTextStripper().getText(doc);
        }
    }

    private static byte[] render(PreparedInvoice invoice, Mark mark) throws IOException {
        byte[] pdf = DanfeRenderer.render(Xml.write(new InvoiceXmlBuilder("razao-teste", null).build(invoice)), mark);
        // Para olhar o resultado: -Ddanfe.dir=pasta
        String dir = System.getProperty("danfe.dir");
        if (dir != null) {
            Files.write(Path.of(dir, "danfe-" + mark + "-" + invoice.items().size() + ".pdf"), pdf);
        }
        return pdf;
    }

    @Test
    void showsTheTotalWithReformTaxesAndTheirBox() throws IOException {
        var icms = new Icms(0, "00", n("1200.00"), null, n("12"), n("144.00"), null, null, null);
        var invoice = Invoices.invoice(Environment.TEST, TaxRegime.REGULAR, TaxLayout.REGULAR, Invoices.company("9012345678"), 1234,
            Invoices.item(icms, null, null, Invoices.full("1056.00", "109.82", "0.53", "0.53")));
        String text = text(render(invoice, Mark.TEST), 1);
        assertThat(text).contains("TOTAL DO IBS, CBS E IS", "109,82", "1.310,88", "000.001.234", "FOLHA 1/1",
            "Mercadinho Tatuí LTDA", invoice.key().value().replaceAll("(.{4})(?=.)", "$1 "));
        // O nome do destinatário em homologação também diz "sem valor fiscal": a marca tem de ser uma vez a mais.
        assertThat(times(text, "SEMVALORFISCAL")).isEqualTo(times(text(render(invoice, Mark.NONE), 1), "SEMVALORFISCAL") + 1);
    }

    /** A marca é escrita na diagonal e o extrator de texto a parte em linhas. */
    private static int times(String text, String mark) {
        return text.replaceAll("\\s", "").split(mark, -1).length - 1;
    }

    /** Descrição sem espaço, nome comprido e muitos itens: nada se perde e as folhas são numeradas. */
    @Test
    void manyItemsContinueOnTheNextPage() throws IOException {
        var icms = Icms.withoutTax(0, "102", null);
        var items = IntStream.rangeClosed(1, 90).mapToObj(i -> new Item(i, "COD-" + i,
            i == 5 ? "X".repeat(120) : "Produto número " + i + " com descrição que ocupa mais de uma linha na coluna do DANFE", "10063021",
            null, null, "5102", "UN", n("1"), n("10.1234567891"), n("10.12"), "01", icms, Invoices.NO_CONTRIBUTION,
            Invoices.NO_CONTRIBUTION, null, Invoices.full("10.12", "0.08", "0.01", "0.00"))).toArray(Item[]::new);
        var invoice = Invoices.invoice(Environment.PRODUCTION, TaxRegime.SIMPLIFIED, TaxLayout.SIMPLIFIED, Invoices.person("52998224725"), 7, items);
        String text = text(render(invoice, Mark.CANCELLED), 4);
        assertThat(text).contains("COD-90", "FOLHA 4/4", "Simples Nacional");
        assertThat(times(text, "CANCELADA")).isPositive();
    }

    @Test
    void barcodeHasTheCode128Length() {
        assertThat(Arrays.stream(Code128.widths("3".repeat(44))).sum()).as("início, 22 pares, verificador e fim").isEqualTo(11 * 24 + 13);
        assertThat(Arrays.stream(Code128.widths("352704" + "12ABC34501DE35" + "5".repeat(24))).sum())
            .as("3 pares, troca, 14 letras, troca, 12 pares").isEqualTo(11 * (1 + 3 + 1 + 14 + 1 + 12 + 1) + 13);
    }
}
