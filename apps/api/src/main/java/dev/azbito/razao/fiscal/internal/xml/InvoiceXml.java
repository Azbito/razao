package dev.azbito.razao.fiscal.internal.xml;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import dev.azbito.razao.fiscal.AccessKey;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.xml.XmlSignature;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Lê o XML autorizado da NF-e, da NFC-e ({@code nfeProc}) e o do cancelamento ({@code procEventoNFe}).
 * Recusa o que não tem valor fiscal: sem protocolo, de homologação, ou mexido depois de assinado.
 */
public final class InvoiceXml {

    private static final String NS = "http://www.portalfiscal.inf.br/nfe";
    private static final Set<String> AUTHORIZED = Set.of("100", "150");
    private static final Set<String> EVENT_REGISTERED = Set.of("135", "136", "155");
    private static final Set<String> CANCELLATIONS = Set.of("110111", "110112");
    /** 1 normal, 2 complementar. Ajuste, devolução e notas de crédito e débito têm regras próprias. */
    private static final Set<String> PURPOSES = Set.of("1", "2");

    private InvoiceXml() {
    }

    public sealed interface Content permits ImportedInvoice, ImportedCancellation {
    }

    /** A NF-e {@code accessKey} foi cancelada na SEFAZ. */
    public record ImportedCancellation(String accessKey, String reason) implements Content {
    }

    /**
     * @param key            chave de acesso: 44 posições na NF-e, 50 na NFS-e
     * @param competence     dia da prestação do serviço; nulo na nota de mercadoria
     * @param outgoing        saída de quem emitiu; falso na nota de entrada que o próprio comprador emite
     * @param issuerSimplified quem emitiu é do Simples: CBS e IBS estão dentro do preço
     * @param recipient       nulo no cupom sem CPF
     */
    public record ImportedInvoice(String key, String model, String series, String number, OffsetDateTime issuedAt, LocalDate competence,
                                  boolean outgoing, boolean issuerSimplified, Party issuer, Party recipient, List<Item> items,
                                  Totals totals) implements Content {
    }

    /** @param taxId CNPJ ou CPF; nulo para estrangeiro */
    public record Party(String taxId, String name) {
    }

    /**
     * @param commodityCode NCM; nulo no serviço
     * @param serviceCode   NBS, e {@code serviceListCode} o código da lista nacional de serviços
     * @param taxSituation          nulo quando a nota não traz o grupo da CBS e do IBS
     * @param value        produtos menos desconto, mais frete, seguro e outras despesas
     * @param base         base da CBS e do IBS
     * @param activityCode atividade do Simples ({@code cAtivSN}), se informada
     */
    public record Item(String description, String commodityCode, String serviceCode, String serviceListCode, String taxSituation,
                       String taxClassification, BigDecimal quantity, String unit, BigDecimal value,
                       BigDecimal base, Tax cbs, Tax ibsState, Tax ibsCity, BigDecimal selectiveTax, String activityCode) {
    }

    /** @param rate alíquota efetiva, em percentual */
    public record Tax(BigDecimal rate, BigDecimal amount) {

        static final Tax NONE = new Tax(BigDecimal.ZERO, zero());
    }

    /**
     * @param invoice      {@code vNF}, sem CBS, IBS e Imposto Seletivo e antes das retenções
     * @param withReform   {@code vNFTot}, com eles; nulo se a nota não informa
     * @param icms         destacado ou, do fornecedor do Simples, o crédito que ele passa adiante
     */
    public record Totals(BigDecimal invoice, BigDecimal withReform, BigDecimal icms, BigDecimal pis, BigDecimal cofins, BigDecimal ipi,
                         BigDecimal icmsSt, BigDecimal iss, BigDecimal issWithheld, BigDecimal federalWithheld) {
    }

    public static Content read(Document doc) {
        Element root = doc.getDocumentElement();
        if (NS.equals(root.getNamespaceURI())) {
            switch (root.getLocalName()) {
                case "nfeProc":
                    return invoice(root);
                case "procEventoNFe":
                    return cancellation(root);
                case "NFe":
                    throw new BusinessRuleException(ErrorCode.FIS_023);
                default:
                    break;
            }
        }
        if (ServiceInvoiceXml.NS.equals(root.getNamespaceURI())) {
            return ServiceInvoiceXml.read(root);
        }
        throw new BusinessRuleException(ErrorCode.FIS_021);
    }

    // ------------------------------------------------------------------ evento

    private static ImportedCancellation cancellation(Element root) {
        Element info = child(child(root, "evento"), "infEvento");
        Element reply = child(child(root, "retEvento"), "infEvento");
        if (info == null || reply == null) {
            throw new BusinessRuleException(ErrorCode.FIS_021);
        }
        if (!CANCELLATIONS.contains(text(info, "tpEvento"))) {
            throw new BusinessRuleException(ErrorCode.FIS_025);
        }
        requireProduction(info);
        if (!EVENT_REGISTERED.contains(text(reply, "cStat")) || !text(info, "chNFe").equals(text(reply, "chNFe"))) {
            throw new BusinessRuleException(ErrorCode.FIS_023);
        }
        requireIntact(info);
        String reason = text(child(info, "detEvento"), "xJust");
        return new ImportedCancellation(text(info, "chNFe"), reason == null || reason.isBlank() ? "Cancelada na SEFAZ" : reason.strip());
    }

    // ------------------------------------------------------------------ nota

    private static ImportedInvoice invoice(Element root) {
        Element inf = child(child(root, "NFe"), "infNFe");
        if (inf == null) {
            throw new BusinessRuleException(ErrorCode.FIS_021);
        }
        Element ide = child(inf, "ide");
        requireProduction(ide);
        AccessKey key = key(inf.getAttribute("Id"));
        Element protocol = child(child(root, "protNFe"), "infProt");
        if (protocol == null || !AUTHORIZED.contains(text(protocol, "cStat")) || !key.value().equals(text(protocol, "chNFe"))) {
            throw new BusinessRuleException(ErrorCode.FIS_023);
        }
        requireIntact(inf);
        String digest = text(protocol, "digVal");
        if (digest != null && XmlSignature.digest(inf).filter(digest.replaceAll("\\s", "")::equals).isEmpty()) {
            throw new BusinessRuleException(ErrorCode.FIS_024);
        }
        if (!PURPOSES.contains(text(ide, "finNFe"))) {
            throw new BusinessRuleException(ErrorCode.FIS_025);
        }

        Element emit = child(inf, "emit");
        String regime = text(emit, "CRT");
        var items = new ArrayList<Item>();
        BigDecimal simplifiedIcms = zero();
        for (Element det : children(inf, "det")) {
            items.add(item(det));
            simplifiedIcms = simplifiedIcms.add(sum(child(det, "imposto"), "vCredICMSSN"));
        }
        Element total = child(inf, "total");
        Element icmsTot = child(total, "ICMSTot");
        if (items.isEmpty() || icmsTot == null) {
            throw new BusinessRuleException(ErrorCode.FIS_021);
        }
        return new ImportedInvoice(key.value(), text(ide, "mod"), key.series(), key.number(), date(text(ide, "dhEmi")), null,
            "1".equals(text(ide, "tpNF")), "1".equals(regime) || "4".equals(regime), party(emit), party(child(inf, "dest")),
            List.copyOf(items), new Totals(amount(icmsTot, "vNF"), optional(total, "vNFTot"), amount(icmsTot, "vICMS").add(simplifiedIcms),
                amount(icmsTot, "vPIS"), amount(icmsTot, "vCOFINS"), amount(icmsTot, "vIPI").add(amount(icmsTot, "vIPIDevol")),
                amount(icmsTot, "vST").add(amount(icmsTot, "vFCPST")), zero(), zero(), zero()));
    }

    private static Item item(Element det) {
        Element prod = child(det, "prod");
        Element taxes = child(det, "imposto");
        // indTot 0: o item aparece na nota e não soma no total (brinde, kit).
        BigDecimal value = "0".equals(text(prod, "indTot")) ? zero()
            : amount(prod, "vProd").subtract(amount(prod, "vDesc")).add(amount(prod, "vFrete")).add(amount(prod, "vSeg"))
                .add(amount(prod, "vOutro"));
        Element reform = child(taxes, "IBSCBS");
        Element regular = child(reform, "gIBSCBS");
        Element simplified = child(reform, "gTribSN");
        BigDecimal base = zero();
        Tax cbs = Tax.NONE;
        Tax state = Tax.NONE;
        Tax city = Tax.NONE;
        if (regular != null) {
            base = amount(regular, "vBC");
            cbs = tax(child(regular, "gCBS"), "CBS");
            state = tax(child(regular, "gIBSUF"), "IBSUF");
            city = tax(child(regular, "gIBSMun"), "IBSMun");
        } else if (simplified != null) {
            base = value;
            cbs = tax(child(simplified, "gCBSSN"), "CBSSN");
            state = tax(child(simplified, "gIBSSN"), "IBSSN");
        }
        return new Item(text(prod, "xProd"), text(prod, "NCM"), null, null, text(reform, "CST"), text(reform, "cClassTrib"),
            amount(prod, "qCom"), text(prod, "uCom"), value, base, cbs, state, city, amount(child(taxes, "IS"), "vIS"),
            text(prod, "cAtivSN"));
    }

    /** Com redução, a alíquota que vale é a efetiva. */
    private static Tax tax(Element group, String suffix) {
        if (group == null) {
            return Tax.NONE;
        }
        BigDecimal effective = optional(child(group, "gRed"), "pAliqEfet");
        return new Tax(effective == null ? amount(group, "p" + suffix) : effective, amount(group, "v" + suffix));
    }

    static Party party(Element e) {
        if (e == null) {
            return null;
        }
        String taxId = text(e, "CNPJ") == null ? text(e, "CPF") : text(e, "CNPJ");
        return new Party(taxId, text(e, "xNome"));
    }

    // ------------------------------------------------------------------ conferências

    static void requireProduction(Element info) {
        if (!"1".equals(text(info, "tpAmb"))) {
            throw new BusinessRuleException(ErrorCode.FIS_022);
        }
    }

    static void requireIntact(Element signed) {
        if (!XmlSignature.intact(signed)) {
            throw new BusinessRuleException(ErrorCode.FIS_024);
        }
    }

    private static AccessKey key(String id) {
        try {
            return new AccessKey(id.replaceFirst("^NFe", ""));
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException(ErrorCode.FIS_007, id);
        }
    }

    // ------------------------------------------------------------------ leitura, sempre de filhos diretos

    static Element child(Element parent, String name) {
        List<Element> found = children(parent, name);
        return found.isEmpty() ? null : found.getFirst();
    }

    static List<Element> children(Element parent, String name) {
        var found = new ArrayList<Element>();
        for (Node n = parent == null ? null : parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && name.equals(e.getLocalName())) {
                found.add(e);
            }
        }
        return found;
    }

    static String text(Element parent, String name) {
        Element e = child(parent, name);
        return e == null ? null : e.getTextContent().strip();
    }

    static BigDecimal optional(Element parent, String name) {
        String value = text(parent, name);
        try {
            return value == null || value.isEmpty() ? null : new BigDecimal(value);
        } catch (NumberFormatException e) {
            throw new BusinessRuleException(ErrorCode.FIS_021);
        }
    }

    static BigDecimal amount(Element parent, String name) {
        BigDecimal value = optional(parent, name);
        return value == null ? zero() : value;
    }

    private static BigDecimal sum(Element parent, String name) {
        BigDecimal total = zero();
        var found = parent == null ? null : parent.getElementsByTagNameNS("*", name);
        for (int i = 0; found != null && i < found.getLength(); i++) {
            total = total.add(new BigDecimal(found.item(i).getTextContent().strip()));
        }
        return total;
    }

    static OffsetDateTime date(String value) {
        try {
            return OffsetDateTime.parse(String.valueOf(value));
        } catch (DateTimeParseException e) {
            throw new BusinessRuleException(ErrorCode.FIS_021);
        }
    }

    static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(2);
    }
}
