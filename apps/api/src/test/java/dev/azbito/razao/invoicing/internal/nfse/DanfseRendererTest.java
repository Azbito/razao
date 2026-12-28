package dev.azbito.razao.invoicing.internal.nfse;

import static dev.azbito.razao.invoicing.internal.nfse.Declarations.amounts;
import static dev.azbito.razao.invoicing.internal.nfse.Declarations.issued;
import static dev.azbito.razao.invoicing.internal.nfse.Declarations.regular;
import static dev.azbito.razao.invoicing.internal.nfse.Declarations.sefin;
import static dev.azbito.razao.invoicing.internal.nfse.Declarations.with;
import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.NotFoundException;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.MultiFormatReader;
import dev.azbito.razao.invoicing.internal.nfse.ServiceDeclaration.Regime;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

class DanfseRendererTest {

    private static String text(byte[] pdf) throws IOException {
        try (var document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).as("a nota técnica exige uma página só").isEqualTo(1);
            return new PDFTextStripper().getText(document);
        }
    }

    /** {@code -Ddanfse.out=pasta} grava os PDF para conferir a olho. */
    private static byte[] render(String name, String xml, boolean cancelled) throws IOException {
        byte[] pdf = DanfseRenderer.render(xml, cancelled);
        String folder = System.getProperty("danfse.out");
        if (folder != null) {
            Files.write(Path.of(folder, name + ".pdf"), pdf);
        }
        return pdf;
    }

    @Test
    void showsTheInvoice() throws IOException {
        String xml = issued(sefin(), with(Regime.REGULAR, amounts("10000.00", "500.00", true, null, "441.75", "1045.00", "142.50")));
        String key = IssuedServiceInvoice.read(xml).accessKey();
        assertThat(text(render("regular", xml, false)))
            .contains("DANFSe v2.1", "NFS-e SEM VALIDADE JURÍDICA", key, "14/04/2027", "11.222.333/0001-81", "Atacado Curitiba LTDA",
                "Curitiba / PR", "4106902 / 80.010-000", "Av. Sete de Setembro, 200, Sala 5, Centro", "01.01.01", "1.1502.10.00",
                "Retido pelo Tomador", "R$ 475,00", "R$ 2.104,25", "R$ 7.395,75", "R$ 938,60", "R$ 8.343,37", "000 / 000001",
                "O DESTINATÁRIO É O PRÓPRIO TOMADOR/ADQUIRENTE DA OPERAÇÃO",
                "Totais Aproximados dos Tributos cfe. Lei nº 12.741/2012: Federais: R$ 988,00")
            .doesNotContain("CANCELADA", "SIMPLES NACIONAL", "PIS - Débito");
    }

    @Test
    void theQrCodeOpensTheOfficialConsultation() throws IOException, NotFoundException {
        String xml = issued(sefin(), regular());
        BufferedImage page;
        try (var document = Loader.loadPDF(DanfseRenderer.render(xml, false))) {
            page = new PDFRenderer(document).renderImageWithDPI(0, 200);
        }
        int left = page.getWidth() * 165 / 210;
        int[] pixels = page.getRGB(left, 0, page.getWidth() - left, page.getHeight() / 6, null, 0, page.getWidth() - left);
        var source = new RGBLuminanceSource(page.getWidth() - left, page.getHeight() / 6, pixels);
        assertThat(new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(source))).getText())
            .isEqualTo("https://www.nfse.gov.br/ConsultaPublica/?tpc=1&chave=" + IssuedServiceInvoice.read(xml).accessKey());
    }

    /** O texto maior que cabe na nota não empurra os valores nem os totais da Lei 12.741 para fora da página. */
    @Test
    void theLongestTextStillFitsOnePage() throws IOException {
        String longest = "Manutenção preventiva e corretiva de equipamentos conforme contrato. ".repeat(40).substring(0, 2000).strip();
        String xml = issued(sefin(), with(Regime.SIMPLIFIED, amounts("10000.00", "500.00", true, "2.79"), longest, longest));
        assertThat(text(render("simples-longo", xml, false)))
            .contains("SIMPLES NACIONAL", "Optante - Microempresa ou Empresa", "VALOR LÍQUIDO DA NFS-e + IBS/CBS", "...",
                "Alíquota no Simples Nacional: 11,20%");
    }

    @Test
    void marksACancelledInvoice() throws IOException {
        // A marca é escrita na diagonal, e o extrator de texto a parte em linhas.
        assertThat(text(render("cancelada", issued(sefin(), regular()), true)).replaceAll("\\s", "")).contains("CANCELADA");
    }
}
