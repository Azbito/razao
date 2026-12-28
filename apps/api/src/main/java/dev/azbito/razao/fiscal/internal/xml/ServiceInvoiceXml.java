package dev.azbito.razao.fiscal.internal.xml;

import static dev.azbito.razao.fiscal.internal.xml.InvoiceXml.amount;
import static dev.azbito.razao.fiscal.internal.xml.InvoiceXml.child;
import static dev.azbito.razao.fiscal.internal.xml.InvoiceXml.date;
import static dev.azbito.razao.fiscal.internal.xml.InvoiceXml.optional;
import static dev.azbito.razao.fiscal.internal.xml.InvoiceXml.party;
import static dev.azbito.razao.fiscal.internal.xml.InvoiceXml.requireIntact;
import static dev.azbito.razao.fiscal.internal.xml.InvoiceXml.requireProduction;
import static dev.azbito.razao.fiscal.internal.xml.InvoiceXml.text;
import static dev.azbito.razao.fiscal.internal.xml.InvoiceXml.zero;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.regex.Pattern;

import dev.azbito.razao.fiscal.internal.xml.InvoiceXml.Content;
import dev.azbito.razao.fiscal.internal.xml.InvoiceXml.ImportedCancellation;
import dev.azbito.razao.fiscal.internal.xml.InvoiceXml.ImportedInvoice;
import dev.azbito.razao.fiscal.internal.xml.InvoiceXml.Item;
import dev.azbito.razao.fiscal.internal.xml.InvoiceXml.Party;
import dev.azbito.razao.fiscal.internal.xml.InvoiceXml.Tax;
import dev.azbito.razao.fiscal.internal.xml.InvoiceXml.Totals;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;

import org.w3c.dom.Element;

/**
 * Lê a NFS-e do padrão nacional ({@code NFSe}) e os eventos que a cancelam. Vale para a nota do emissor
 * nacional e para a do município que usa o mesmo leiaute. A NFS-e em leiaute próprio de prefeitura não entra.
 */
final class ServiceInvoiceXml {

    static final String NS = "http://www.sped.fazenda.gov.br/nfse";
    private static final String MODEL = "91";
    private static final int MAX_DESCRIPTION = 500;
    private static final Pattern KEY = Pattern.compile("NFS(\\d{9}[0-9A-Z]{14}\\d{22}[0-9A-Z]{4}\\d)");
    /** Cancelamento, cancelamento por substituição, cancelamento deferido pelo fisco e cancelamento de ofício. */
    private static final List<String> CANCELLATIONS = List.of("e101101", "e105102", "e105104", "e305101");
    private static final String SIMPLIFIED_NONE = "1";
    private static final String ISSUED_BY_PROVIDER = "1";
    private static final String ISS_NOT_WITHHELD = "1";

    private ServiceInvoiceXml() {
    }

    static Content read(Element root) {
        return switch (root.getLocalName()) {
            case "NFSe" -> invoice(root);
            case "evento" -> cancellation(root);
            case "DPS", "pedRegEvento" -> throw new BusinessRuleException(ErrorCode.FIS_023);
            default -> throw new BusinessRuleException(ErrorCode.FIS_021);
        };
    }

    private static ImportedCancellation cancellation(Element root) {
        Element event = child(root, "infEvento");
        Element request = child(child(event, "pedRegEvento"), "infPedReg");
        if (request == null) {
            throw new BusinessRuleException(ErrorCode.FIS_021);
        }
        Element detail = CANCELLATIONS.stream().map(name -> child(request, name)).filter(e -> e != null).findFirst()
            .orElseThrow(() -> new BusinessRuleException(ErrorCode.FIS_025));
        requireProduction(request);
        requireIntact(event);
        String reason = text(detail, "xMotivo");
        return new ImportedCancellation(text(request, "chNFSe"), reason == null || reason.isBlank() ? "Cancelada no município" : reason);
    }

    private static ImportedInvoice invoice(Element root) {
        Element inf = child(root, "infNFSe");
        Element declaration = child(child(inf, "DPS"), "infDPS");
        Element values = child(inf, "valores");
        if (declaration == null || values == null) {
            throw new BusinessRuleException(ErrorCode.FIS_021);
        }
        requireProduction(declaration);
        requireIntact(inf);
        var key = KEY.matcher(inf.getAttribute("Id"));
        if (!key.matches()) {
            throw new BusinessRuleException(ErrorCode.FIS_007, inf.getAttribute("Id"));
        }

        Element declared = child(declaration, "valores");
        Element taxes = child(declared, "trib");
        Element city = child(taxes, "tribMun");
        Element federal = child(child(taxes, "tribFed"), "piscofins");
        Element service = child(child(declaration, "serv"), "cServ");
        Element provider = child(declaration, "prest");
        Element reform = child(inf, "IBSCBS");
        Element reformTotals = child(reform, "totCIBS");
        Element situation = child(child(child(declaration, "IBSCBS"), "valores"), "trib");

        BigDecimal iss = amount(values, "vISSQN");
        BigDecimal withheld = amount(values, "vTotalRet");
        String withholding = text(city, "tpRetISSQN");
        BigDecimal issWithheld = withholding == null || ISS_NOT_WITHHELD.equals(withholding) ? zero() : iss.min(withheld);
        // O valor líquido já vem sem as retenções; o total da nota é antes delas.
        BigDecimal total = amount(values, "vLiq").add(withheld);
        BigDecimal withReform = optional(reformTotals, "vTotNF");

        boolean simplified = !SIMPLIFIED_NONE.equals(text(child(provider, "regTrib"), "opSimpNac"));
        var item = item(service, situation, total, reform, reformTotals, simplified);
        return new ImportedInvoice(key.group(1), MODEL, null, text(inf, "nNFSe"), date(text(declaration, "dhEmi")),
            day(text(declaration, "dCompet")), true, simplified,
            issuer(inf, declaration, provider), party(child(declaration, "toma")), List.of(item),
            new Totals(total, withReform == null ? null : withReform.add(withheld), zero(), amount(federal, "vPis"),
                amount(federal, "vCofins"), zero(), zero(), iss, issWithheld, withheld.subtract(issWithheld)));
    }

    private static Item item(Element service, Element situation, BigDecimal value, Element reform, Element totals, boolean simplified) {
        Element values = child(reform, "valores");
        Element ibs = child(totals, "gIBS");
        Tax cbs = new Tax(amount(child(values, "fed"), "pAliqEfetCBS"), amount(child(totals, "gCBS"), "vCBS"));
        Tax state = new Tax(amount(child(values, "uf"), "pAliqEfetUF"), amount(child(ibs, "gIBSUFTot"), "vIBSUF"));
        Tax city = new Tax(amount(child(values, "mun"), "pAliqEfetMun"), amount(child(ibs, "gIBSMunTot"), "vIBSMun"));
        BigDecimal base = amount(values, "vBC");
        if (simplified) {
            // CBS e IBS estão dentro da guia única do prestador e são o crédito de quem compra. Sem o grupo
            // deles na nota não há crédito a aproveitar: o do regime regular seria maior que o imposto pago.
            Element inside = child(totals, "gTribSN");
            cbs = inside == null ? Tax.NONE : new Tax(amount(inside, "pCBSSN"), amount(inside, "vCBSSN"));
            state = inside == null ? Tax.NONE : new Tax(amount(inside, "pIBSSN"), amount(inside, "vIBSSN"));
            city = Tax.NONE;
            base = value;
        }
        String description = text(service, "xDescServ").replaceAll("\\s+", " ");
        return new Item(description.substring(0, Math.min(description.length(), MAX_DESCRIPTION)), null, text(service, "cNBS"),
            text(service, "cTribNac"), text(situation, "CST"), text(situation, "cClassTrib"), BigDecimal.ONE, "UN", value, base,
            cbs, state, city, zero(), null);
    }

    /** O nome do prestador está em {@code emit}; na nota emitida pelo tomador, no próprio {@code prest}. */
    private static Party issuer(Element inf, Element declaration, Element provider) {
        if (ISSUED_BY_PROVIDER.equals(text(declaration, "tpEmit"))) {
            return party(child(inf, "emit"));
        }
        return party(provider);
    }

    private static LocalDate day(String value) {
        try {
            return LocalDate.parse(String.valueOf(value));
        } catch (DateTimeParseException e) {
            throw new BusinessRuleException(ErrorCode.FIS_021);
        }
    }
}
