package dev.azbito.razao.invoicing.internal.nfse;

import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.amount;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.element;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.text;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import dev.azbito.razao.companies.Cities;
import dev.azbito.razao.invoicing.internal.nfe.NfeText;
import dev.azbito.razao.invoicing.internal.nfe.Xml;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDPageContentStream.AppendMode;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Element;

/**
 * DANFSe v2.1, a representação impressa da NFS-e, no modelo da Nota Técnica 008 do comitê gestor da NFS-e
 * (v1.03.01). O serviço oficial que gerava este PDF foi desligado em agosto de 2026. Tem uma página só, e
 * tudo vem do XML; o nome dos municípios sai do código do IBGE. Medidas em centímetros.
 */
public final class DanfseRenderer {

    private static final float CM = 72f / 2.54f;
    private static final float[] COLUMN = {0.30f, 5.41f, 10.51f, 15.62f};
    private static final float COLUMN_WIDTH = 5.09f;
    private static final float LEFT = 0.30f;
    private static final float WIDTH = 20.40f;
    private static final float BOTTOM = 29.40f;
    private static final float ROW = 0.65f;
    private static final float PAD = 0.10f;
    private static final float LINE = 0.30f;
    /** O que sobra para as informações complementares: a descrição do serviço não pode empurrá-las para fora. */
    private static final float NOTES = 2.60f;
    private static final int MAX_NOTES = 1997;
    private static final Color SHADE = new Color(0xF2, 0xF2, 0xF2);
    private static final PDFont REGULAR = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDFont BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final DecimalFormatSymbols PT = DecimalFormatSymbols.getInstance(Locale.of("pt", "BR"));
    private static final String CONSULTATION = "https://www.nfse.gov.br/ConsultaPublica/?tpc=1&chave=";
    private static final int LAST_YEAR_OF_PIS_COFINS = 2026;

    private static final Map<String, String> ISSUER = Map.of("1", "Prestador", "2", "Tomador", "3", "Intermediário");
    private static final Map<String, String> SITUATION = Map.of("100", "NFS-e Gerada", "102", "NFS-e de Decisão Judicial",
        "103", "NFS-e Avulsa", "107", "NFS-e MEI");
    private static final Map<String, String> SIMPLIFIED = Map.of("1", "Não Optante",
        "2", "Optante - Microempreendedor Individual (MEI)", "3", "Optante - Microempresa ou Empresa de Pequeno Porte (ME/EPP)");
    private static final Map<String, String> SIMPLIFIED_REGIME = Map.of(
        "1", "Regime de apuração dos tributos federais e municipal pelo SN",
        "2", "Regime de apuração dos tributos federais pelo SN e ISSQN por fora do SN",
        "3", "Regime de apuração dos tributos federais e municipal por fora do SN");
    private static final Map<String, String> ISS_TAXATION = Map.of("1", "Operação Tributável", "2", "Imunidade",
        "3", "Exportação de Serviço", "4", "Não Incidência");
    private static final Map<String, String> ISS_WITHHOLDING = Map.of("1", "Não Retido", "2", "Retido pelo Tomador",
        "3", "Retido pelo Intermediário");
    private static final Map<String, String> CONTRIBUTIONS = Map.of("0", "PIS/COFINS/CSLL Não Retidos", "1", "PIS/COFINS Retidos",
        "2", "PIS/COFINS Não Retidos", "3", "PIS/COFINS/CSLL Retidos", "4", "PIS/COFINS Retidos, CSLL Não Retido",
        "5", "PIS Retido, COFINS/CSLL Não Retido", "6", "COFINS Retido, PIS/CSLL Não Retido",
        "7", "PIS Não Retido, COFINS/CSLL Retidos", "8", "PIS/COFINS Não Retidos, CSLL Retido",
        "9", "COFINS Não Retido, PIS/CSLL Retidos");

    private DanfseRenderer() {
    }

    /** @param xml a {@code NFSe} autorizada */
    public static byte[] render(String xml, boolean cancelled) {
        try (var pdf = new PDDocument(); var out = new ByteArrayOutputStream()) {
            new Drawing(pdf, element(Xml.read(xml).getDocumentElement(), "infNFSe")).draw(cancelled);
            pdf.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static final class Drawing {

        private final PDDocument pdf;
        private final Element inf;
        private final Element declaration;
        private final Element declared;
        private final Element reform;
        private final String key;
        private final float height;
        private PDPageContentStream out;
        private float y;

        Drawing(PDDocument pdf, Element inf) {
            this.pdf = pdf;
            this.inf = Objects.requireNonNull(inf, "infNFSe");
            this.declaration = Objects.requireNonNull(element(inf, "DPS", "infDPS"), "infDPS");
            this.declared = element(declaration, "valores");
            this.reform = element(inf, "IBSCBS");
            this.key = inf.getAttribute("Id").replaceFirst("^NFS", "");
            this.height = PDRectangle.A4.getHeight();
        }

        void draw(boolean cancelled) throws IOException {
            pdf.getDocumentInformation().setTitle("DANFSe " + key);
            var page = new PDPage(PDRectangle.A4);
            pdf.addPage(page);
            out = new PDPageContentStream(pdf, page);
            header();
            identification();
            provider();
            customer();
            single("DESTINATÁRIO DA OPERAÇÃO", "O DESTINATÁRIO É O PRÓPRIO TOMADOR/ADQUIRENTE DA OPERAÇÃO");
            single("INTERMEDIÁRIO DA OPERAÇÃO", "INTERMEDIÁRIO DA OPERAÇÃO NÃO IDENTIFICADO NA NFS-e");
            service();
            cityTax();
            federalTax();
            reformTax();
            simplified();
            totals();
            notes();
            out.setLineWidth(1);
            out.addRect(LEFT * CM - 2, height - (BOTTOM + 0.05f) * CM, WIDTH * CM + 4, (BOTTOM + 0.05f - 0.25f) * CM);
            out.stroke();
            out.close();
            if (cancelled) {
                stamp(page);
            }
        }

        private void header() throws IOException {
            shade(LEFT, 0.30f, WIDTH, 1.16f);
            var logo = logo();
            float logoWidth = 3.90f;
            float logoHeight = logoWidth * logo.getHeight() / logo.getWidth();
            out.drawImage(logo, 0.40f * CM, height - (0.88f + logoHeight / 2) * CM, logoWidth * CM, logoHeight * CM);
            centered(BOLD, 9, 0.68f, "DANFSe v2.1");
            centered(BOLD, 9, 1.02f, "Documento Auxiliar da NFS-e");
            boolean test = !"1".equals(text(declaration, "tpAmb"));
            if (test) {
                out.setNonStrokingColor(new Color(0xFF, 0, 0));
                centered(BOLD, 9, 1.36f, "NFS-e SEM VALIDADE JURÍDICA");
                out.setNonStrokingColor(Color.BLACK);
            }
            var place = wrap("Município: " + Objects.requireNonNullElse(text(inf, "xLocEmi"), "-") + " / " + text(inf, "emit", "enderNac", "UF"),
                REGULAR, 8, COLUMN_WIDTH - 2 * PAD);
            for (int i = 0; i < Math.min(2, place.size()); i++) {
                write(REGULAR, 8, COLUMN[3] + PAD, 0.58f + i * 0.31f, place.get(i));
            }
            write(REGULAR, 6, COLUMN[3] + PAD, 1.15f,
                "Ambiente Gerador: " + ("1".equals(text(inf, "ambGer")) ? "Prefeitura" : "Sistema Nacional da NFS-e"));
            write(REGULAR, 6, COLUMN[3] + PAD, 1.38f, "Tipo de Ambiente: " + (test ? "Homologação" : "Produção"));
            y = 1.48f;
        }

        private void identification() throws IOException {
            line(y);
            qrCode();
            identified(0, y, "CHAVE DE ACESSO DA NFS-e", key);
            y += 0.72f;
            identified(0, y, "NÚMERO DA NFS-e", text(inf, "nNFSe"));
            identified(1, y, "COMPETÊNCIA DA NFS-e", day(text(declaration, "dCompet")));
            identified(2, y, "DATA E HORA DA EMISSÃO DA NFS-e", time(text(inf, "dhProc")));
            y += 0.70f;
            identified(0, y, "NÚMERO DA DPS", text(declaration, "nDPS"));
            identified(1, y, "SÉRIE DA DPS", text(declaration, "serie"));
            identified(2, y, "DATA E HORA DA EMISSÃO DA DPS", time(text(declaration, "dhEmi")));
            y += 0.70f;
            shade(LEFT, y, COLUMN_WIDTH, 0.70f);
            identified(0, y, "EMITENTE DA NFS-e", ISSUER.get(text(declaration, "tpEmit")));
            identified(1, y, "SITUAÇÃO DA NFS-e", SITUATION.get(text(inf, "cStat")));
            identified(2, y, "FINALIDADE", "0".equals(text(declaration, "finNFSe")) ? "NFS-e regular" : null);
            y += 0.72f;
        }

        private void qrCode() throws IOException {
            BitMatrix matrix;
            try {
                matrix = new QRCodeWriter().encode(CONSULTATION + key, BarcodeFormat.QR_CODE, 1, 1, Map.of(EncodeHintType.MARGIN, 0));
            } catch (WriterException e) {
                throw new IllegalStateException(e);
            }
            float left = 17.38f;
            float top = 1.58f;
            float module = 1.72f / matrix.getWidth();
            for (int row = 0; row < matrix.getHeight(); row++) {
                for (int column = 0; column < matrix.getWidth(); column++) {
                    if (matrix.get(column, row)) {
                        // Uma sobra mínima entre os quadrados evita riscos brancos na impressão.
                        out.addRect((left + column * module) * CM, height - (top + (row + 1) * module) * CM, module * CM + 0.05f, module * CM + 0.05f);
                    }
                }
            }
            out.fill();
            String[] authenticity = {"A autenticidade desta NFS-e pode ser verificada", "pela leitura deste código QR ou pela consulta da",
                "chave de acesso no portal nacional da NFS-e"};
            for (int i = 0; i < authenticity.length; i++) {
                write(REGULAR, 6, COLUMN[3] + PAD, 3.60f + i * 0.24f, authenticity[i]);
            }
        }

        private void provider() throws IOException {
            Element prest = element(declaration, "prest");
            Element emit = element(inf, "emit");
            Element address = element(emit, "enderNac");
            person("PRESTADOR / FORNECEDOR", emit, text(prest, "IM"), address,
                Stream.of(text(address, "xLgr"), text(address, "nro"), text(address, "xCpl"), text(address, "xBairro")));
            Element regime = element(prest, "regTrib");
            field(0, y, 1, "Simples Nacional na Data de Competência", SIMPLIFIED.get(text(regime, "opSimpNac")));
            field(1, y, 2, "Regime de Apuração Tributária pelo SN", description(SIMPLIFIED_REGIME, text(regime, "regApTribSN")));
            field(3, y, 1, "Reg. Apur. Tributária pelo SN para IBS/CBS", null);
            y += ROW;
        }

        private void customer() throws IOException {
            Element toma = element(declaration, "toma");
            if (toma == null) {
                single("TOMADOR / ADQUIRENTE", "TOMADOR/ADQUIRENTE DA OPERAÇÃO NÃO IDENTIFICADO NA NFS-e");
                return;
            }
            Element address = element(toma, "end");
            person("TOMADOR / ADQUIRENTE", toma, text(toma, "IM"), element(address, "endNac"),
                Stream.of(text(address, "xLgr"), text(address, "nro"), text(address, "xCpl"), text(address, "xBairro")));
        }

        private void person(String title, Element person, @Nullable String registration, @Nullable Element place, Stream<String> address)
            throws IOException {
            block(title);
            field(1, y, 1, "CNPJ / CPF / NIF", taxId(person));
            field(2, y, 1, "Indicador Municipal (Inscrição)", registration);
            field(3, y, 1, "Telefone", text(person, "fone"));
            y += ROW;
            field(0, y, 2, "Nome / Nome Empresarial", text(person, "xNome"));
            field(2, y, 1, "Município / Sigla UF", city(text(place, "cMun")));
            field(3, y, 1, "Código IBGE / CEP", place == null ? null : text(place, "cMun") + " / " + postalCode(text(place, "CEP")));
            y += ROW;
            field(0, y, 2, "Endereço", address.filter(Objects::nonNull).collect(Collectors.joining(", ")));
            field(2, y, 2, "E-mail", text(person, "email"));
            y += ROW;
        }

        private void service() throws IOException {
            Element serv = element(declaration, "serv");
            Element code = element(serv, "cServ");
            block("SERVIÇO PRESTADO");
            String national = text(code, "cTribNac").replaceFirst("(\\d{2})(\\d{2})(\\d{2})", "$1.$2.$3");
            String municipal = text(code, "cTribMun");
            field(1, y, 1, "Código de Tributação Nacional / Municipal", municipal == null ? national : national + " / " + municipal);
            field(2, y, 1, "Código da NBS", Objects.requireNonNullElse(text(code, "cNBS"), "")
                .replaceFirst("(\\d)(\\d{4})(\\d{2})(\\d{2})", "$1.$2.$3.$4"));
            String place = city(text(serv, "locPrest", "cLocPrestacao"));
            field(3, y, 1, "Local da Prestação / Sigla UF / País", place == null ? text(inf, "xLocPrestacao") : place + " / BR");
            y += ROW;
            String nationalName = Objects.requireNonNullElseGet(text(inf, "xTribMun"), () -> text(inf, "xTribNac"));
            write(REGULAR, 7, LEFT + PAD, y + 0.22f, fit(nationalName, REGULAR, 7, WIDTH - 2 * PAD));
            y += 0.36f;
            write(BOLD, 6, LEFT + PAD, y + 0.22f, "Descrição do Serviço");
            y += 0.28f;
            // O que resta da página, tirando os blocos de baixo, que têm altura fixa.
            var lines = wrap(text(code, "xDescServ"), REGULAR, 7, WIDTH - 2 * PAD);
            int fitting = Math.max(2, (int) ((BOTTOM - y - below()) / LINE));
            if (lines.size() > fitting) {
                lines = new ArrayList<>(lines.subList(0, fitting));
                lines.set(fitting - 1, fit(lines.getLast() + " ...", REGULAR, 7, WIDTH - 2 * PAD));
            }
            for (String line : lines) {
                write(REGULAR, 7, LEFT + PAD, y + 0.24f, line);
                y += LINE;
            }
            y += 0.10f;
        }

        private float below() {
            int rows = 2 + (hasCityDetails() ? 1 : 0) + (contributionsApply() ? 2 : 1) + (reform == null ? 1 : 4)
                + (optedForSimplified() ? 2 : 0) + 2;
            return rows * ROW + NOTES;
        }

        private boolean optedForSimplified() {
            return !"1".equals(text(declaration, "prest", "regTrib", "opSimpNac"));
        }

        private boolean contributionsApply() {
            return LocalDate.parse(text(declaration, "dCompet")).getYear() <= LAST_YEAR_OF_PIS_COFINS;
        }

        private boolean hasCityDetails() {
            return text(inf, "valores", "tpBM") != null || text(inf, "valores", "vCalcAjusteBCISSQN") != null
                || element(declared, "vDescCondIncond") != null;
        }

        private void cityTax() throws IOException {
            Element values = element(inf, "valores");
            Element tax = element(declared, "trib", "tribMun");
            block("TRIBUTAÇÃO MUNICIPAL (ISSQN)");
            field(1, y, 1, "Tipo de Tributação do ISSQN", ISS_TAXATION.get(text(tax, "tribISSQN")));
            String place = city(text(inf, "cLocIncid"));
            field(2, y, 2, "Município / Sigla UF / País de Incidência do ISSQN", place == null ? null : place + " / BR");
            y += ROW;
            if (hasCityDetails()) {
                field(0, y, 1, "Benefício Municipal", text(values, "tpBM"));
                field(1, y, 1, "Cálculo do BM", moneyOrNull(values, "vCalcBM"));
                field(2, y, 1, "Total de Ajustes (Deduções/Reduções)", moneyOrNull(values, "vCalcAjusteBCISSQN"));
                field(3, y, 1, "Desconto Incondicionado", moneyOrNull(element(declared, "vDescCondIncond"), "vDescIncond"));
                y += ROW;
            }
            field(0, y, 1, "BC ISSQN", moneyOrNull(values, "vBC"));
            field(1, y, 1, "Alíquota Aplicada", rateOrNull(values, "pAliqAplic"));
            field(2, y, 1, "Retenção do ISSQN", ISS_WITHHOLDING.get(text(tax, "tpRetISSQN")));
            field(3, y, 1, "ISSQN Apurado", moneyOrNull(values, "vISSQN"));
            y += ROW;
        }

        private void federalTax() throws IOException {
            Element federal = element(declared, "trib", "tribFed");
            Element contributions = element(federal, "piscofins");
            String withholding = text(contributions, "tpRetPisCofins");
            boolean withheld = "1".equals(withholding);
            BigDecimal social = amount(federal, "vRetCSLL");
            if (withheld) {
                social = social.add(amount(contributions, "vPis")).add(amount(contributions, "vCofins"));
            }
            block("TRIBUTAÇÃO FEDERAL (EXCETO CBS)");
            field(1, y, 1, "IRRF", moneyOrNull(federal, "vRetIRRF"));
            field(2, y, 1, "Contribuição Previdenciária - Retida", moneyOrNull(federal, "vRetCP"));
            field(3, y, 1, "Contribuições Sociais - Retidas", social.signum() == 0 ? null : money(social));
            y += ROW;
            if (contributionsApply()) {
                field(0, y, 1, "PIS - Débito Apuração Própria", withheld ? money(BigDecimal.ZERO) : moneyOrNull(contributions, "vPis"));
                field(1, y, 1, "COFINS - Débito Apuração Própria", withheld ? money(BigDecimal.ZERO) : moneyOrNull(contributions, "vCofins"));
                field(2, y, 2, "Descrição Contrib. Sociais - Retidas", CONTRIBUTIONS.get(Objects.requireNonNullElse(withholding, "")));
                y += ROW;
            }
        }

        private void reformTax() throws IOException {
            Element situation = element(declaration, "IBSCBS", "valores", "trib");
            block("TRIBUTAÇÃO IBS / CBS");
            field(1, y, 1, "CST / cClassTrib", situation == null ? null : text(situation, "CST") + " / " + text(situation, "cClassTrib"));
            String incidence = text(reform, "cLocalidadeIncid");
            field(2, y, 2, "Indicador de Operação / Código IBGE Incidência / Município Incidência / Sigla UF",
                Stream.of(text(declaration, "IBSCBS", "cIndOp"), incidence, city(incidence)).filter(Objects::nonNull)
                    .collect(Collectors.joining(" / ")));
            y += ROW;
            if (reform == null) {
                return;
            }
            Element values = element(reform, "valores");
            Element totals = element(reform, "totCIBS");
            Element contributions = element(declared, "trib", "tribFed", "piscofins");
            BigDecimal adjustments = amount(declared, "vDescCondIncond", "vDescIncond").add(amount(values, "vCalcAjusteBCIBSCBS"))
                .add(amount(inf, "valores", "vISSQN")).add(amount(contributions, "vPis")).add(amount(contributions, "vCofins")).abs();
            field(0, y, 1, "Ajustes da Base de Cálculo", money(adjustments));
            field(1, y, 1, "Base de Cálculo Após Ajustes", moneyOrNull(values, "vBC"));
            field(2, y, 1, "Red. Alíquota IBS / Red. Alíquota CBS", Stream.of(text(values, "uf", "pRedAliqUF"),
                text(values, "mun", "pRedAliqMun"), text(values, "fed", "pRedAliqCBS")).allMatch(Objects::isNull) ? null
                : rate(amount(values, "uf", "pRedAliqUF")) + " / " + rate(amount(values, "mun", "pRedAliqMun")) + " / "
                    + rate(amount(values, "fed", "pRedAliqCBS")));
            field(3, y, 1, "Alíquota - IBS UF / IBS Mun", rate(amount(values, "uf", "pIBSUF")) + " / " + rate(amount(values, "mun", "pIBSMun")));
            y += ROW;
            field(0, y, 1, "Alíq. Efetiva Municipal - IBS", rateOrNull(element(values, "mun"), "pAliqEfetMun"));
            field(1, y, 1, "Valor Apurado Municipal - IBS", moneyOrNull(element(totals, "gIBS", "gIBSMunTot"), "vIBSMun"));
            field(2, y, 1, "Alíq. Efetiva Estadual - IBS", rateOrNull(element(values, "uf"), "pAliqEfetUF"));
            field(3, y, 1, "Valor Apurado Estadual - IBS", moneyOrNull(element(totals, "gIBS", "gIBSUFTot"), "vIBSUF"));
            y += ROW;
            field(0, y, 1, "Valor Total Apurado - IBS", moneyOrNull(element(totals, "gIBS"), "vIBSTot"));
            field(1, y, 1, "Alíquota - CBS", rateOrNull(element(values, "fed"), "pCBS"));
            field(2, y, 1, "Alíquota Efetiva - CBS", rateOrNull(element(values, "fed"), "pAliqEfetCBS"));
            field(3, y, 1, "Valor Total Apurado - CBS", moneyOrNull(element(totals, "gCBS"), "vCBS"));
            y += ROW;
        }

        private void simplified() throws IOException {
            if (!optedForSimplified()) {
                return;
            }
            Element values = element(reform, "totCIBS", "gTribSN");
            block("SIMPLES NACIONAL");
            field(1, y, 1, "Receita Bruta no Simples Nacional", moneyOrNull(element(reform, "valores"), "vReceitaBrutaSN"));
            y += ROW;
            field(0, y, 1, "Alíq. Total do IBS no Simples Nacional", rateOrNull(values, "pIBSSN"));
            field(1, y, 1, "Valor Apurado do IBS no Simples Nacional", moneyOrNull(values, "vIBSSN"));
            field(2, y, 1, "Alíq. da CBS no Simples Nacional", rateOrNull(values, "pCBSSN"));
            field(3, y, 1, "Valor Apurado da CBS no Simples Nacional", moneyOrNull(values, "vCBSSN"));
            y += ROW;
        }

        private void totals() throws IOException {
            Element values = element(inf, "valores");
            Element discounts = element(declared, "vDescCondIncond");
            BigDecimal net = amount(values, "vLiq");
            BigDecimal reformTotal = amount(reform, "totCIBS", "gIBS", "vIBSTot").add(amount(reform, "totCIBS", "gCBS", "vCBS"));
            block("VALOR TOTAL DA NFS-e");
            field(1, y, 1, "VALOR DA OPERAÇÃO / SERVIÇO", moneyOrNull(element(declared, "vServPrest"), "vServ"));
            field(2, y, 1, "Desconto Incondicionado", moneyOrNull(discounts, "vDescIncond"));
            field(3, y, 1, "Desconto Condicionado", moneyOrNull(discounts, "vDescCond"));
            y += ROW;
            shade(COLUMN[3], y, WIDTH + LEFT - COLUMN[3], ROW);
            field(0, y, 1, "Total das Retenções (ISSQN / Federais)", moneyOrNull(values, "vTotalRet"));
            field(1, y, 1, "VALOR LÍQUIDO DA NFS-e", money(net));
            field(2, y, 1, "Total do IBS/CBS", reform == null ? null : money(reformTotal));
            field(3, y, 1, "VALOR LÍQUIDO DA NFS-e + IBS/CBS",
                money(text(reform, "totCIBS", "vTotNF") == null ? net : amount(reform, "totCIBS", "vTotNF")));
            y += ROW;
        }

        /** Ordem da nota técnica, separada por barras. Os totais da Lei 12.741 são obrigatórios e não podem ser cortados. */
        private void notes() throws IOException {
            line(y);
            write(BOLD, 7, LEFT + PAD, y + 0.28f, "INFORMAÇÕES COMPLEMENTARES");
            y += 0.40f;
            String taxes = approximateTaxes();
            String contributor = text(declaration, "serv", "infoCompl", "xInfComp");
            String city = text(inf, "xOutInf");
            var parts = new ArrayList<String>();
            if (contributor != null) {
                parts.add("Inf. Cont.: " + abbreviate(contributor, MAX_NOTES - taxes.length()));
            }
            if (city != null) {
                parts.add("Inf. A. T. Mun.: " + city);
            }
            parts.add(taxes);
            var lines = wrap(String.join(" | ", parts), REGULAR, 7, WIDTH - 2 * PAD);
            int fitting = (int) ((BOTTOM - y) / LINE);
            for (int cut = MAX_NOTES; lines.size() > fitting && contributor != null && cut > 0; cut -= 100) {
                parts.set(0, "Inf. Cont.: " + abbreviate(contributor, cut));
                lines = wrap(String.join(" | ", parts), REGULAR, 7, WIDTH - 2 * PAD);
            }
            for (String line : lines) {
                write(REGULAR, 7, LEFT + PAD, y + 0.24f, line);
                y += LINE;
            }
        }

        private String approximateTaxes() {
            Element total = element(declared, "trib", "totTrib");
            Element values = element(total, "vTotTrib");
            Element rates = element(total, "pTotTrib");
            String prefix = "Totais Aproximados dos Tributos cfe. Lei nº 12.741/2012: ";
            if (values != null) {
                return prefix + "Federais: " + money(amount(values, "vTotTribFed")) + "; Estaduais: " + money(amount(values, "vTotTribEst"))
                    + "; Municipais: " + money(amount(values, "vTotTribMun"));
            }
            if (rates != null) {
                return prefix + "Federais: " + rate(amount(rates, "pTotTribFed")) + "; Estaduais: " + rate(amount(rates, "pTotTribEst"))
                    + "; Municipais: " + rate(amount(rates, "pTotTribMun"));
            }
            return prefix + (text(total, "pTotTribSN") == null ? "não informados"
                : "Alíquota no Simples Nacional: " + rate(amount(total, "pTotTribSN")));
        }

        // ---------------------------------------------------------------- desenho

        private void block(String title) throws IOException {
            line(y);
            shade(LEFT, y, COLUMN_WIDTH, ROW);
            write(BOLD, 7, LEFT + PAD, y + 0.28f, title);
        }

        /** Bloco que não se aplica: só o aviso, numa linha. */
        private void single(String title, String message) throws IOException {
            block(title);
            write(REGULAR, 7, COLUMN[1] + PAD, y + 0.40f, message);
            y += ROW;
        }

        private void identified(int column, float top, String label, @Nullable String value) throws IOException {
            write(BOLD, 7, COLUMN[column] + PAD, top + 0.26f, label);
            write(REGULAR, 7, COLUMN[column] + PAD, top + 0.56f, blankAsDash(value));
        }

        private void field(int column, float top, int span, String label, @Nullable String value) throws IOException {
            float width = COLUMN_WIDTH * span - PAD - 0.02f;
            // O modelo põe em 7 pontos os rótulos em maiúsculas; o resto tem 6.
            float size = label.startsWith("VALOR ") && label.equals(label.toUpperCase(Locale.ROOT).replace("NFS-E", "NFS-e")) ? 7 : 6;
            write(BOLD, size, COLUMN[column] + PAD, top + 0.24f, fit(label, BOLD, size, width));
            write(REGULAR, 7, COLUMN[column] + PAD, top + 0.53f, fit(blankAsDash(value), REGULAR, 7, width));
        }

        private void line(float at) throws IOException {
            out.setLineWidth(0.5f);
            out.moveTo(LEFT * CM, height - at * CM);
            out.lineTo((LEFT + WIDTH) * CM, height - at * CM);
            out.stroke();
        }

        private void shade(float left, float top, float width, float tall) throws IOException {
            out.setNonStrokingColor(SHADE);
            out.addRect(left * CM, height - (top + tall) * CM, width * CM, tall * CM);
            out.fill();
            out.setNonStrokingColor(Color.BLACK);
        }

        private void write(PDFont font, float size, float left, float baseline, String text) throws IOException {
            out.beginText();
            out.setFont(font, size);
            out.newLineAtOffset(left * CM, height - baseline * CM);
            out.showText(printable(text));
            out.endText();
        }

        private void centered(PDFont font, float size, float baseline, String text) throws IOException {
            write(font, size, COLUMN[1] + (2 * COLUMN_WIDTH - width(font, size, text)) / 2, baseline, text);
        }

        private PDImageXObject logo() throws IOException {
            try (InputStream in = Objects.requireNonNull(DanfseRenderer.class.getClassLoader().getResourceAsStream("nfse/logo.png"))) {
                return PDImageXObject.createFromByteArray(pdf, in.readAllBytes(), "logo");
            }
        }

        private void stamp(PDPage page) throws IOException {
            try (var over = new PDPageContentStream(pdf, page, AppendMode.APPEND, true, true)) {
                var transparency = new PDExtendedGraphicsState();
                transparency.setNonStrokingAlphaConstant(0.5f);
                over.setGraphicsStateParameters(transparency);
                over.setNonStrokingColor(new Color(0xA6, 0xA6, 0xA6));
                float size = 80;
                float half = REGULAR.getStringWidth("CANCELADA") / 1000 * size / 2;
                double angle = Math.toRadians(45);
                over.beginText();
                over.setFont(REGULAR, size);
                over.setTextMatrix(Matrix.getRotateInstance(angle, (float) (page.getMediaBox().getWidth() / 2 - half * Math.cos(angle)),
                    (float) (height / 2 - half * Math.sin(angle))));
                over.showText("CANCELADA");
                over.endText();
            }
        }
    }

    // -------------------------------------------------------------------- texto

    private static String blankAsDash(@Nullable String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    private static @Nullable String description(Map<String, String> names, @Nullable String code) {
        return code == null ? null : names.get(code);
    }

    /** Só o que as fontes do PDF têm. */
    private static String printable(String text) {
        return Objects.requireNonNullElse(NfeText.clean(text, Integer.MAX_VALUE), "");
    }

    private static float width(PDFont font, float size, String text) throws IOException {
        return font.getStringWidth(printable(text)) / 1000 * size / CM;
    }

    private static String fit(String text, PDFont font, float size, float width) throws IOException {
        if (width(font, size, text) <= width) {
            return text;
        }
        String cut = text;
        while (!cut.isEmpty() && width(font, size, cut + "...") > width) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut.strip() + "...";
    }

    private static String abbreviate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, Math.max(0, max)).strip() + "...";
    }

    private static List<String> wrap(String text, PDFont font, float size, float width) throws IOException {
        var lines = new ArrayList<String>();
        var line = new StringBuilder();
        for (String word : printable(text).split(" ")) {
            String rest = word;
            // Palavra maior que a linha (um endereço de internet, por exemplo) é cortada.
            while (width(font, size, rest) > width) {
                int cut = rest.length() - 1;
                while (width(font, size, rest.substring(0, cut)) > width) {
                    cut--;
                }
                if (!line.isEmpty()) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                lines.add(rest.substring(0, cut));
                rest = rest.substring(cut);
            }
            if (!line.isEmpty() && width(font, size, line + " " + rest) > width) {
                lines.add(line.toString());
                line.setLength(0);
            }
            line.append(line.isEmpty() ? "" : " ").append(rest);
        }
        if (!line.isEmpty()) {
            lines.add(line.toString());
        }
        return lines;
    }

    private static String money(BigDecimal value) {
        return "R$ " + new DecimalFormat("#,##0.00", PT).format(value);
    }

    private static @Nullable String moneyOrNull(@Nullable Element parent, String name) {
        return text(parent, name) == null ? null : money(amount(parent, name));
    }

    private static String rate(BigDecimal value) {
        return new DecimalFormat("#,##0.00##", PT).format(value) + "%";
    }

    private static @Nullable String rateOrNull(@Nullable Element parent, String name) {
        return text(parent, name) == null ? null : rate(amount(parent, name));
    }

    private static String day(String value) {
        return DAY.format(LocalDate.parse(value));
    }

    private static String time(String value) {
        return TIME.format(OffsetDateTime.parse(value));
    }

    private static @Nullable String city(@Nullable String code) {
        return code == null ? null : Cities.find(Integer.parseInt(code)).map(c -> c.name() + " / " + c.state()).orElse(code);
    }

    private static String postalCode(@Nullable String code) {
        return code == null ? "-" : code.replaceFirst("(\\d{2})(\\d{3})(\\d{3})", "$1.$2-$3");
    }

    private static @Nullable String taxId(Element person) {
        String company = text(person, "CNPJ");
        if (company != null) {
            return company.replaceFirst("(.{2})(.{3})(.{3})(.{4})(.{2})", "$1.$2.$3/$4-$5");
        }
        String individual = text(person, "CPF");
        return individual == null ? text(person, "NIF") : individual.replaceFirst("(\\d{3})(\\d{3})(\\d{3})(\\d{2})", "$1.$2.$3-$4");
    }
}
