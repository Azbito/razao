package dev.azbito.razao.invoicing.internal.nfe;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;
import org.w3c.dom.Element;

/**
 * DANFE em retrato: a representação impressa da NF-e, feita só do que está no XML. Traz o quadro
 * "Total do IBS, CBS e IS" logo depois do cálculo do ICMS quando a nota tem esses tributos.
 */
public final class DanfeRenderer {

    /** Texto atravessado na página quando o papel não vale como nota. */
    public enum Mark {
        NONE(null), TEST("SEM VALOR FISCAL"), CANCELLED("CANCELADA"), NOT_AUTHORIZED("NÃO AUTORIZADA");

        final String text;

        Mark(String text) {
            this.text = text;
        }
    }

    private static final float MM = 72f / 25.4f;
    private static final float LEFT = 7;
    private static final float WIDTH = 196;
    private static final float BOTTOM = 290;
    /** Altura dos dados adicionais no pé da última folha. */
    private static final float NOTES = 32;
    private static final PDFont REGULAR = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDFont BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final DecimalFormatSymbols PT = DecimalFormatSymbols.getInstance(Locale.of("pt", "BR"));
    private static final Map<String, String> FREIGHT = Map.of("0", "0 - Remetente (CIF)", "1", "1 - Destinatário (FOB)",
        "2", "2 - Terceiros", "3", "3 - Próprio, remetente", "4", "4 - Próprio, destinatário", "9", "9 - Sem frete");
    private static final Map<String, String> PAYMENT = Map.ofEntries(Map.entry("01", "Dinheiro"), Map.entry("02", "Cheque"),
        Map.entry("03", "Cartão de crédito"), Map.entry("04", "Cartão de débito"), Map.entry("05", "Crédito loja"),
        Map.entry("14", "Duplicata mercantil"), Map.entry("15", "Boleto"), Map.entry("16", "Depósito"), Map.entry("17", "PIX"),
        Map.entry("18", "Transferência"), Map.entry("90", "Sem pagamento"), Map.entry("99", "Outros"));

    /** Colunas dos produtos: título, largura em mm, alinhado à direita. */
    private record Column(String title, float width, boolean right) {
    }

    private static final List<Column> COLUMNS = List.of(new Column("CÓDIGO", 18, false), new Column("DESCRIÇÃO DO PRODUTO", 58, false),
        new Column("NCM", 14, false), new Column("CST", 9, false), new Column("CFOP", 9, false), new Column("UN", 8, false),
        new Column("QTD", 15, true), new Column("V. UNIT", 16, true), new Column("V. TOTAL", 16, true), new Column("BC ICMS", 15, true),
        new Column("ICMS", 10, true), new Column("% ICMS", 8, true));

    private DanfeRenderer() {
    }

    public static byte[] render(String xml, Mark mark) {
        try (var pdf = new PDDocument(); var out = new ByteArrayOutputStream()) {
            new Drawing(pdf, Xml.read(xml).getDocumentElement(), mark).draw();
            pdf.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static final class Drawing {

        private final PDDocument pdf;
        private final Element inf;
        private final Element protocol;
        private final String key;
        private final Mark mark;
        private final List<PDPage> pages = new ArrayList<>();
        private PDPageContentStream out;
        private float y;

        Drawing(PDDocument pdf, Element root, Mark mark) {
            this.pdf = pdf;
            this.inf = Xml.element(root, "infNFe");
            this.protocol = Xml.element(root, "infProt");
            this.key = inf.getAttribute("Id").substring(3);
            this.mark = mark;
        }

        void draw() throws IOException {
            var info = pdf.getDocumentInformation();
            info.setTitle("DANFE " + key);
            newPage(true);
            recipient();
            taxes();
            freight();
            products();
            additional();
            out.close();
            stampPages();
        }

        private void newPage(boolean first) throws IOException {
            if (out != null) {
                out.close();
            }
            var page = new PDPage(PDRectangle.A4);
            pdf.addPage(page);
            pages.add(page);
            out = new PDPageContentStream(pdf, page);
            y = 7;
            if (first) {
                stub();
            }
            header();
        }

        /** Canhoto: a prova de entrega que fica com quem vendeu. */
        private void stub() throws IOException {
            Element emit = Xml.element(inf, "emit");
            Element dest = Xml.element(inf, "dest");
            box(LEFT, y, 160, 9, null, null);
            text(REGULAR, 6, LEFT + 1, y + 3, fit("RECEBEMOS DE " + value(emit, "xNome")
                + " OS PRODUTOS DA NOTA FISCAL ELETRÔNICA AO LADO. EMISSÃO: " + day(value(Xml.element(inf, "ide"), "dhEmi"))
                + "  TOTAL: " + total(), REGULAR, 6, 157));
            text(REGULAR, 6, LEFT + 1, y + 6.5f, fit("DESTINATÁRIO: " + value(dest, "xNome"), REGULAR, 6, 157));
            box(LEFT, y + 9, 45, 8, "DATA DE RECEBIMENTO", "");
            box(LEFT + 45, y + 9, 115, 8, "IDENTIFICAÇÃO E ASSINATURA DO RECEBEDOR", "");
            box(LEFT + 160, y, 36, 17, null, null);
            center(BOLD, 11, LEFT + 160, 36, y + 5.5f, "NF-e");
            center(BOLD, 8, LEFT + 160, 36, y + 10, "Nº " + number());
            center(BOLD, 8, LEFT + 160, 36, y + 14, "SÉRIE " + series());
            y += 19;
            out.setLineDashPattern(new float[] {3, 2}, 0);
            line(LEFT, y, LEFT + WIDTH, y);
            out.setLineDashPattern(new float[0], 0);
            y += 2;
        }

        private void header() throws IOException {
            Element ide = Xml.element(inf, "ide");
            Element emit = Xml.element(inf, "emit");
            Element address = Xml.element(emit, "enderEmit");
            box(LEFT, y, 80, 32, null, null);
            float line = y + 6;
            for (String part : wrap(value(emit, "xNome"), BOLD, 10, 76, 2)) {
                center(BOLD, 10, LEFT, 80, line, part);
                line += 4.5f;
            }
            line += 1;
            for (String part : List.of(street(address), value(address, "xBairro") + " - CEP " + zip(value(address, "CEP")),
                    value(address, "xMun") + " - " + value(address, "UF"))) {
                center(REGULAR, 7.5f, LEFT, 80, line, fit(part, REGULAR, 7.5f, 76));
                line += 3.6f;
            }

            box(LEFT + 80, y, 34, 32, null, null);
            center(BOLD, 12, LEFT + 80, 34, y + 5.5f, "DANFE");
            center(REGULAR, 6, LEFT + 80, 34, y + 8.5f, "Documento Auxiliar da");
            center(REGULAR, 6, LEFT + 80, 34, y + 11, "Nota Fiscal Eletrônica");
            text(REGULAR, 7, LEFT + 83, y + 15.5f, "0 - ENTRADA");
            text(REGULAR, 7, LEFT + 83, y + 18.5f, "1 - SAÍDA");
            box(LEFT + 103, y + 13, 7, 6, null, null);
            center(BOLD, 9, LEFT + 103, 7, y + 17.2f, value(ide, "tpNF"));
            center(BOLD, 8, LEFT + 80, 34, y + 23, "Nº " + number());
            center(BOLD, 8, LEFT + 80, 34, y + 26.5f, "SÉRIE " + series());
            // "FOLHA x/y" entra no fim, quando se sabe quantas são.

            box(LEFT + 114, y, 82, 32, null, null);
            barcode(LEFT + 117, y + 2, 76, 11);
            box(LEFT + 114, y + 15, 82, 8, "CHAVE DE ACESSO", key.replaceAll("(.{4})(?=.)", "$1 "));
            center(REGULAR, 6.5f, LEFT + 114, 82, y + 26.5f, "Consulta de autenticidade no portal nacional da NF-e");
            center(REGULAR, 6.5f, LEFT + 114, 82, y + 29.5f, "www.nfe.fazenda.gov.br/portal ou no site da SEFAZ autorizadora");
            y += 32;

            box(LEFT, y, 114, 8, "NATUREZA DA OPERAÇÃO", value(ide, "natOp"));
            box(LEFT + 114, y, 82, 8, "PROTOCOLO DE AUTORIZAÇÃO DE USO", protocol == null ? "SEM PROTOCOLO"
                : value(protocol, "nProt") + "  " + time(value(protocol, "dhRecbto")));
            y += 8;
            box(LEFT, y, 65, 8, "INSCRIÇÃO ESTADUAL", value(emit, "IE"));
            box(LEFT + 65, y, 65, 8, "INSCRIÇÃO ESTADUAL DO SUBST. TRIBUTÁRIO", "");
            box(LEFT + 130, y, 66, 8, "CNPJ", taxId(value(emit, "CNPJ")));
            y += 8;
        }

        private void recipient() throws IOException {
            Element ide = Xml.element(inf, "ide");
            Element dest = Xml.element(inf, "dest");
            Element address = Xml.element(dest, "enderDest");
            title("DESTINATÁRIO");
            box(LEFT, y, 120, 8, "NOME OU RAZÃO SOCIAL", value(dest, "xNome"));
            box(LEFT + 120, y, 46, 8, "CNPJ OU CPF", taxId(Objects.requireNonNullElse(Xml.text(dest, "CNPJ"), value(dest, "CPF"))));
            box(LEFT + 166, y, 30, 8, "DATA DA EMISSÃO", day(value(ide, "dhEmi")));
            y += 8;
            box(LEFT, y, 96, 8, "ENDEREÇO", street(address));
            box(LEFT + 96, y, 46, 8, "BAIRRO", value(address, "xBairro"));
            box(LEFT + 142, y, 24, 8, "CEP", zip(value(address, "CEP")));
            box(LEFT + 166, y, 30, 8, "DATA DA SAÍDA", "");
            y += 8;
            box(LEFT, y, 96, 8, "MUNICÍPIO", value(address, "xMun"));
            box(LEFT + 96, y, 12, 8, "UF", value(address, "UF"));
            box(LEFT + 108, y, 58, 8, "INSCRIÇÃO ESTADUAL", value(dest, "IE"));
            box(LEFT + 166, y, 30, 8, "HORA DA SAÍDA", "");
            y += 8;
            title("PAGAMENTO");
            Element payment = Xml.element(inf, "detPag");
            String method = value(payment, "tPag");
            box(LEFT, y, 98, 8, "FORMA", method + " - " + PAYMENT.getOrDefault(method, "Outra"));
            box(LEFT + 98, y, 98, 8, "VALOR", money(value(payment, "vPag")));
            y += 8;
        }

        private void taxes() throws IOException {
            Element icms = Xml.element(inf, "ICMSTot");
            title("CÁLCULO DO IMPOSTO");
            row(icms, new String[][] {{"BASE DE CÁLC. DO ICMS", "vBC"}, {"VALOR DO ICMS", "vICMS"}, {"BASE DE CÁLC. ICMS ST", "vBCST"},
                {"VALOR DO ICMS ST", "vST"}, {"ICMS UF DESTINO", "vICMSUFDest"}, {"FUNDO DE POBREZA", "vFCPUFDest"},
                {"TOTAL DOS PRODUTOS", "vProd"}});
            row(icms, new String[][] {{"FRETE", "vFrete"}, {"SEGURO", "vSeg"}, {"DESCONTO", "vDesc"}, {"OUTRAS DESPESAS", "vOutro"},
                {"VALOR DO IPI", "vIPI"}, {"PIS + COFINS", null}, {"TOTAL DA NOTA", ""}});
            Element reform = Xml.element(inf, "IBSCBSTot");
            if (reform == null) {
                return;
            }
            title("TOTAL DO IBS, CBS E IS");
            boolean simplified = Xml.element(reform, "gTribSN") != null;
            String[][] cells = simplified
                ? new String[][] {{"REGIME", "Simples Nacional"}, {"VALOR DO IBS", money(value(reform, "vIBSSN"))},
                    {"VALOR DA CBS", money(value(reform, "vCBSSN"))}, {"IMPOSTO SELETIVO", money("0")}}
                : new String[][] {{"BASE DE CÁLCULO", money(value(reform, "vBCIBSCBS"))}, {"IBS ESTADUAL", money(value(reform, "vIBSUF"))},
                    {"IBS MUNICIPAL", money(value(reform, "vIBSMun"))}, {"VALOR DA CBS", money(value(reform, "vCBS"))},
                    {"IMPOSTO SELETIVO", money("0")}};
            float width = WIDTH / cells.length;
            for (int i = 0; i < cells.length; i++) {
                cell(LEFT + i * width, width, cells[i][0], cells[i][1]);
            }
            y += 8;
        }

        private void row(Element source, String[][] cells) throws IOException {
            float width = WIDTH / cells.length;
            for (int i = 0; i < cells.length; i++) {
                String field = cells[i][1];
                String value = field == null
                    ? money(new BigDecimal(value(source, "vPIS")).add(new BigDecimal(value(source, "vCOFINS"))).toPlainString())
                    : field.isEmpty() ? total() : money(value(source, field));
                cell(LEFT + i * width, width, cells[i][0], value);
            }
            y += 8;
        }

        private void cell(float x, float width, String label, String value) throws IOException {
            box(x, y, width, 8, label, null);
            right(BOLD, 8, x, width - 1, y + 6.6f, value);
        }

        private void freight() throws IOException {
            title("TRANSPORTE");
            String mode = value(Xml.element(inf, "transp"), "modFrete");
            box(LEFT, y, WIDTH, 8, "FRETE POR CONTA", FREIGHT.getOrDefault(mode, mode));
            y += 8;
        }

        private void products() throws IOException {
            tableHead();
            float top = y;
            var items = inf.getElementsByTagNameNS(InvoiceXmlBuilder.NS, "det");
            for (int i = 0; i < items.getLength(); i++) {
                var cells = cells((Element) items.item(i));
                var description = wrap(cells[1], REGULAR, 6.5f, COLUMNS.get(1).width() - 2, 6);
                var code = wrap(cells[0], REGULAR, 6.5f, COLUMNS.getFirst().width() - 2, 6);
                float height = Math.max(description.size(), code.size()) * 2.8f + 1.4f;
                if (y + height > BOTTOM) {
                    columnLines(top, y);
                    newPage(false);
                    tableHead();
                    top = y;
                }
                float x = LEFT;
                for (int c = 0; c < COLUMNS.size(); c++) {
                    var column = COLUMNS.get(c);
                    var lines = c == 0 ? code : c == 1 ? description : List.of(cells[c]);
                    for (int l = 0; l < lines.size(); l++) {
                        if (column.right()) {
                            right(REGULAR, 6.5f, x, column.width() - 1, y + 2.9f + l * 2.8f, lines.get(l));
                        } else {
                            text(REGULAR, 6.5f, x + 1, y + 2.9f + l * 2.8f, lines.get(l));
                        }
                    }
                    x += column.width();
                }
                y += height;
                line(LEFT, y, LEFT + WIDTH, y);
            }
            columnLines(top, y);
        }

        private String[] cells(Element det) {
            Element prod = Xml.element(det, "prod");
            Element icms = Xml.element(det, "ICMS");
            String code = Objects.requireNonNullElseGet(Xml.text(icms, "CST"), () -> value(icms, "CSOSN"));
            return new String[] {value(prod, "cProd"), value(prod, "xProd"), value(prod, "NCM"), value(icms, "orig") + code,
                value(prod, "CFOP"), value(prod, "uCom"), decimal(value(prod, "qCom"), 4), decimal(value(prod, "vUnCom"), 10),
                money(value(prod, "vProd")), money(value(icms, "vBC")), money(value(icms, "vICMS")), money(value(icms, "pICMS"))};
        }

        private void tableHead() throws IOException {
            title("PRODUTOS");
            float x = LEFT;
            for (var column : COLUMNS) {
                box(x, y, column.width(), 5, null, null);
                center(BOLD, 5.5f, x, column.width(), y + 3.3f, column.title());
                x += column.width();
            }
            y += 5;
        }

        private void columnLines(float top, float bottom) throws IOException {
            float x = LEFT;
            line(x, top, x, bottom);
            for (var column : COLUMNS) {
                x += column.width();
                line(x, top, x, bottom);
            }
        }

        private void additional() throws IOException {
            String notes = Objects.requireNonNullElse(Xml.text(inf, "infCpl"), "");
            var lines = wrap(notes, REGULAR, 7, 126, Integer.MAX_VALUE);
            if (y > BOTTOM - NOTES) {
                newPage(false);
            }
            y = BOTTOM - NOTES;
            while (true) {
                title("DADOS ADICIONAIS");
                int room = (int) ((BOTTOM - y - 5) / 3);
                box(LEFT, y, 130, BOTTOM - y, "INFORMAÇÕES COMPLEMENTARES", null);
                box(LEFT + 130, y, 66, BOTTOM - y, "RESERVADO AO FISCO", null);
                int shown = Math.min(room, lines.size());
                for (int i = 0; i < shown; i++) {
                    text(REGULAR, 7, LEFT + 1, y + 6 + i * 3, lines.get(i));
                }
                lines = lines.subList(shown, lines.size());
                if (lines.isEmpty()) {
                    return;
                }
                newPage(false);
            }
        }

        /** O que depende do total de folhas, e a marca por cima de tudo. */
        private void stampPages() throws IOException {
            for (int i = 0; i < pages.size(); i++) {
                try (var over = new PDPageContentStream(pdf, pages.get(i), PDPageContentStream.AppendMode.APPEND, true, true)) {
                    out = over;
                    center(BOLD, 7, LEFT + 80, 34, (i == 0 ? 28 : 7) + 30.2f, "FOLHA " + (i + 1) + "/" + pages.size());
                    if (mark.text != null) {
                        var faint = new PDExtendedGraphicsState();
                        faint.setNonStrokingAlphaConstant(0.16f);
                        over.setGraphicsStateParameters(faint);
                        over.setNonStrokingColor(new Color(200, 0, 0));
                        float size = 64;
                        float half = BOLD.getStringWidth(mark.text) / 1000 * size / 2;
                        over.beginText();
                        over.setFont(BOLD, size);
                        double angle = Math.toRadians(50);
                        over.setTextMatrix(Matrix.getRotateInstance(angle,
                            (float) (PDRectangle.A4.getWidth() / 2 - Math.cos(angle) * half),
                            (float) (PDRectangle.A4.getHeight() / 2 - Math.sin(angle) * half)));
                        over.showText(mark.text);
                        over.endText();
                    }
                }
            }
        }

        private void barcode(float x, float top, float width, float height) throws IOException {
            int[] widths = Code128.widths(key);
            int modules = java.util.stream.IntStream.of(widths).sum();
            float module = width / modules;
            float at = x;
            for (int i = 0; i < widths.length; i++) {
                if (i % 2 == 0) {
                    out.addRect(at * MM, pageY(top + height), widths[i] * module * MM, height * MM);
                }
                at += widths[i] * module;
            }
            out.fill();
        }

        // -------------------------------------------------------------- desenho, em milímetros a partir do alto

        private void title(String title) throws IOException {
            text(BOLD, 6.5f, LEFT, y + 3, title);
            y += 4;
        }

        private void box(float x, float top, float width, float height, String label, String value) throws IOException {
            out.setLineWidth(0.5f);
            out.addRect(x * MM, pageY(top + height), width * MM, height * MM);
            out.stroke();
            if (label != null) {
                text(REGULAR, 5, x + 1, top + 2.4f, label);
            }
            if (value != null && !value.isEmpty()) {
                text(BOLD, 8, x + 1, top + 6.6f, fit(value, BOLD, 8, width - 2));
            }
        }

        private void line(float x1, float y1, float x2, float y2) throws IOException {
            out.setLineWidth(0.3f);
            out.moveTo(x1 * MM, pageY(y1));
            out.lineTo(x2 * MM, pageY(y2));
            out.stroke();
        }

        private void text(PDFont font, float size, float x, float baseline, String text) throws IOException {
            out.beginText();
            out.setFont(font, size);
            out.newLineAtOffset(x * MM, pageY(baseline));
            out.showText(printable(text));
            out.endText();
        }

        private void center(PDFont font, float size, float x, float width, float baseline, String text) throws IOException {
            text(font, size, x + (width - width(text, font, size)) / 2, baseline, text);
        }

        private void right(PDFont font, float size, float x, float width, float baseline, String text) throws IOException {
            float actual = width(text, font, size);
            float fitted = actual > width - 1 ? size * (width - 1) / actual : size;
            text(font, fitted, x + width - width(text, font, fitted), baseline, text);
        }

        private static float pageY(float fromTop) {
            return PDRectangle.A4.getHeight() - fromTop * MM;
        }

        private static float width(String text, PDFont font, float size) throws IOException {
            return font.getStringWidth(printable(text)) / 1000 * size / MM;
        }

        /** Encolhe o texto com reticências até caber. */
        private static String fit(String text, PDFont font, float size, float width) throws IOException {
            String fitted = text;
            while (fitted.length() > 1 && width(fitted, font, size) > width) {
                fitted = fitted.substring(0, fitted.length() - 2).stripTrailing() + "…";
            }
            return fitted;
        }

        private static List<String> wrap(String text, PDFont font, float size, float width, int max) throws IOException {
            var lines = new ArrayList<String>();
            var line = new StringBuilder();
            for (String word : text.strip().split("\\s+")) {
                String rest = word;
                while (!rest.isEmpty()) {
                    String joined = line.isEmpty() ? rest : line + " " + rest;
                    if (width(joined, font, size) <= width) {
                        line.setLength(0);
                        line.append(joined);
                        rest = "";
                    } else if (!line.isEmpty()) {
                        lines.add(line.toString());
                        line.setLength(0);
                    } else {
                        int cut = rest.length();
                        while (cut > 1 && width(rest.substring(0, cut), font, size) > width) {
                            cut--;
                        }
                        lines.add(rest.substring(0, cut));
                        rest = rest.substring(cut);
                    }
                }
            }
            if (!line.isEmpty()) {
                lines.add(line.toString());
            }
            if (lines.size() > max) {
                String last = lines.get(max - 1);
                lines.subList(max, lines.size()).clear();
                lines.set(max - 1, fit(last + " …", font, size, width));
            }
            return lines;
        }

        /** As fontes padrão do PDF só têm os caracteres do Windows-1252. */
        private static String printable(String text) {
            var s = new StringBuilder(text.length());
            text.codePoints().forEach(c -> s.appendCodePoint(
                c >= ' ' && c < 0x7F || c >= 0xA0 && c <= 0xFF || c == '…' ? c : '?'));
            return s.toString();
        }

        // -------------------------------------------------------------- valores do XML

        private String number() {
            return "%09d".formatted(Integer.parseInt(value(Xml.element(inf, "ide"), "nNF"))).replaceAll("(.{3})(?=.)", "$1.");
        }

        private String series() {
            return value(Xml.element(inf, "ide"), "serie");
        }

        /** O que o cliente paga: {@code vNFTot} quando CBS e IBS são cobrados por fora. */
        private String total() {
            return money(Objects.requireNonNullElseGet(Xml.text(inf, "vNFTot"), () -> value(Xml.element(inf, "ICMSTot"), "vNF")));
        }

        private static String value(Element parent, String name) {
            return parent == null ? "" : Objects.requireNonNullElse(Xml.text(parent, name), "");
        }

        private static String street(Element address) {
            String extra = value(address, "xCpl");
            return value(address, "xLgr") + ", " + value(address, "nro") + (extra.isEmpty() ? "" : " - " + extra);
        }

        private static String money(String value) {
            return value.isEmpty() ? "0,00" : new DecimalFormat("#,##0.00", PT).format(new BigDecimal(value));
        }

        private static String decimal(String value, int max) {
            return new DecimalFormat("#,##0.00" + "#".repeat(max - 2), PT).format(new BigDecimal(value));
        }

        private static String day(String time) {
            return DAY.format(OffsetDateTime.parse(time));
        }

        private static String time(String time) {
            return TIME.format(OffsetDateTime.parse(time));
        }

        private static String zip(String zip) {
            return zip.length() == 8 ? zip.substring(0, 5) + "-" + zip.substring(5) : zip;
        }

        private static String taxId(String id) {
            return switch (id.length()) {
                case 14 -> id.replaceFirst("(.{2})(.{3})(.{3})(.{4})(.{2})", "$1.$2.$3/$4-$5");
                case 11 -> id.replaceFirst("(.{3})(.{3})(.{3})(.{2})", "$1.$2.$3-$4");
                default -> id;
            };
        }
    }
}
