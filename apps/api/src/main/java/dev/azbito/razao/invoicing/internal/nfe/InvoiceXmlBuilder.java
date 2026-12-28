package dev.azbito.razao.invoicing.internal.nfe;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.function.Function;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Address;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Contribution;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.IbsCbs;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.InterstateShare;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Item;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Portion;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Recipient;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.TaxLayout;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Escreve o XML da NF-e, leiaute 4.00 com o grupo IBSCBS da reforma tributária (NT 2025.002) e os
 * campos do Simples Nacional (NT 2026.005).
 * A ordem dos elementos segue o XSD oficial; o teste valida o resultado contra ele.
 */
public final class InvoiceXmlBuilder {

    public static final String NS = "http://www.portalfiscal.inf.br/nfe";
    public static final String VERSION = "4.00";
    /** Exigido pela SEFAZ no nome do destinatário em homologação (regra 598). */
    static final String TEST_RECIPIENT_NAME = "NF-E EMITIDA EM AMBIENTE DE HOMOLOGACAO - SEM VALOR FISCAL";
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx");

    private final String applicationVersion;
    private final TechnicalContact contact;

    /** Quem responde pelo sistema emissor. Alguns estados recusam a nota sem este grupo. */
    public record TechnicalContact(String taxId, String name, String email, String phone) {
    }

    /** @param contact nulo para não informar */
    public InvoiceXmlBuilder(String applicationVersion, TechnicalContact contact) {
        this.applicationVersion = applicationVersion;
        this.contact = contact;
    }

    public Document build(PreparedInvoice n) {
        Document doc = newDocument();
        Element nfe = doc.createElementNS(NS, "NFe");
        doc.appendChild(nfe);
        Element inf = el(nfe, "infNFe");
        inf.setAttribute("versao", VERSION);
        inf.setAttribute("Id", n.key().id());
        inf.setIdAttribute("Id", true);

        ide(inf, n);
        issuer(inf, n);
        recipient(inf, n);
        for (Item item : n.items()) {
            detail(inf, n, item);
        }
        totals(inf, n);
        Element transp = el(inf, "transp");
        el(transp, "modFrete", n.freightMode());
        payment(el(el(inf, "pag"), "detPag"), n);
        String info = NfeText.clean(n.additionalInformation(), 5000);
        if (info != null && !info.isEmpty()) {
            el(el(inf, "infAdic"), "infCpl", info);
        }
        if (contact != null) {
            Element tech = el(inf, "infRespTec");
            el(tech, "CNPJ", contact.taxId());
            el(tech, "xContato", NfeText.clean(contact.name(), 60));
            el(tech, "email", contact.email());
            el(tech, "fone", contact.phone());
        }
        return doc;
    }

    private void payment(Element detPag, PreparedInvoice n) {
        String method = n.paymentMethod();
        el(detPag, "tPag", method);
        if ("99".equals(method)) {
            el(detPag, "xPag", "Outros");
        }
        el(detPag, "vPag", "90".equals(method) ? "0.00" : money(n.payable()));
        if ("03".equals(method) || "04".equals(method) || "17".equals(method)) {
            el(el(detPag, "card"), "tpIntegra", 2); // pagamento sem ligação com o sistema emissor
        }
    }

    private void ide(Element inf, PreparedInvoice n) {
        Element ide = el(inf, "ide");
        el(ide, "cUF", n.issuer().address().stateCode());
        el(ide, "cNF", "%08d".formatted(n.randomCode()));
        el(ide, "natOp", NfeText.clean(n.operationDescription(), 60));
        el(ide, "mod", 55);
        el(ide, "serie", n.series());
        el(ide, "nNF", n.number());
        el(ide, "dhEmi", DATE_TIME.format(n.issuedAt()));
        el(ide, "tpNF", 1);
        el(ide, "idDest", n.interstate() ? 2 : 1);
        el(ide, "cMunFG", n.issuer().address().cityCode());
        el(ide, "tpImp", 1);
        el(ide, "tpEmis", 1);
        el(ide, "cDV", n.key().checkDigit());
        el(ide, "tpAmb", n.environment().code);
        el(ide, "finNFe", n.purpose());
        el(ide, "indFinal", n.finalConsumer() ? 1 : 0);
        el(ide, "indPres", n.buyerPresence());
        if (n.buyerPresence() == 2 || n.buyerPresence() == 3 || n.buyerPresence() == 4 || n.buyerPresence() == 9) {
            el(ide, "indIntermed", 0); // venda em site próprio, sem marketplace
        }
        el(ide, "procEmi", 0);
        el(ide, "verProc", applicationVersion);
    }

    private void issuer(Element inf, PreparedInvoice n) {
        var e = n.issuer();
        Element emit = el(inf, "emit");
        el(emit, "CNPJ", e.taxId());
        el(emit, "xNome", NfeText.clean(e.legalName(), 60));
        address(el(emit, "enderEmit"), e.address());
        el(emit, "IE", e.stateRegistration());
        el(emit, "CRT", e.taxRegime().regimeCode);
    }

    private void recipient(Element inf, PreparedInvoice n) {
        var d = n.recipient();
        Element dest = el(inf, "dest");
        if (d.taxId() != null) {
            el(dest, "CNPJ", d.taxId());
        } else {
            el(dest, "CPF", d.personTaxId());
        }
        el(dest, "xNome", n.environment() == PreparedInvoice.Environment.TEST ? TEST_RECIPIENT_NAME : NfeText.clean(d.name(), 60));
        address(el(dest, "enderDest"), d.address());
        boolean exempt = Recipient.EXEMPT.equals(d.stateRegistration());
        el(dest, "indIEDest", exempt ? 2 : d.taxpayer() ? 1 : 9);
        if (d.taxpayer() && !exempt) {
            el(dest, "IE", d.stateRegistration());
        }
        if (d.email() != null && !d.email().isBlank()) {
            el(dest, "email", d.email());
        }
    }

    private void address(Element parent, Address e) {
        el(parent, "xLgr", NfeText.clean(e.street(), 60));
        el(parent, "nro", NfeText.clean(e.number(), 60));
        if (e.complement() != null && !e.complement().isBlank()) {
            el(parent, "xCpl", NfeText.clean(e.complement(), 60));
        }
        el(parent, "xBairro", NfeText.clean(e.district(), 60));
        el(parent, "cMun", e.cityCode());
        el(parent, "xMun", NfeText.clean(e.city(), 60));
        el(parent, "UF", e.state());
        el(parent, "CEP", e.postalCode());
        el(parent, "cPais", 1058);
        el(parent, "xPais", "BRASIL");
    }

    private void detail(Element inf, PreparedInvoice n, Item item) {
        Element det = el(inf, "det");
        det.setAttribute("nItem", String.valueOf(item.number()));
        String gtin = item.gtin() == null ? "SEM GTIN" : item.gtin();

        Element prod = el(det, "prod");
        el(prod, "cProd", NfeText.clean(item.code(), 60));
        el(prod, "cEAN", gtin);
        el(prod, "xProd", NfeText.clean(item.description(), 120));
        el(prod, "NCM", item.commodityCode());
        if (item.substitutionCode() != null) {
            el(prod, "CEST", item.substitutionCode());
        }
        if (item.icms().benefitCode() != null) {
            el(prod, "cBenef", item.icms().benefitCode());
        }
        el(prod, "CFOP", item.operationCode());
        el(prod, "uCom", item.unit());
        el(prod, "qCom", quantity(item.quantity()));
        el(prod, "vUnCom", unitPrice(item.unitPrice()));
        el(prod, "vProd", money(item.amount()));
        el(prod, "cEANTrib", gtin);
        el(prod, "uTrib", item.unit());
        el(prod, "qTrib", quantity(item.quantity()));
        el(prod, "vUnTrib", unitPrice(item.unitPrice()));
        el(prod, "indTot", 1);
        if (item.activityCode() != null) {
            el(prod, "cAtivSN", item.activityCode());
        }

        Element tax = el(det, "imposto");
        icms(el(tax, "ICMS"), item.icms());
        if (n.taxLayout().pisCofins) {
            contribution(el(tax, "PIS"), "PIS", item.pis());
            contribution(el(tax, "COFINS"), "COFINS", item.cofins());
        }
        if (item.interstateShare() != null) {
            interstateShare(el(tax, "ICMSUFDest"), item.interstateShare());
        }
        if (n.taxLayout().cbsIbs) {
            ibsCbs(el(tax, "IBSCBS"), item.ibsCbs(), n.taxLayout() == TaxLayout.SIMPLIFIED);
        }
        if (n.taxLayout().addedToTotal) {
            el(det, "vItem", money(n.itemTotal(item)));
        }
    }

    private void icms(Element icms, PreparedInvoice.Icms i) {
        String group = switch (i.taxSituation()) {
            case "00" -> "ICMS00";
            case "20" -> "ICMS20";
            case "40", "41", "50" -> "ICMS40";
            case "60" -> "ICMS60";
            case "101" -> "ICMSSN101";
            case "102", "103", "300", "400" -> "ICMSSN102";
            case "500" -> "ICMSSN500";
            case "900" -> "ICMSSN900";
            default -> throw new IllegalArgumentException("CST/CSOSN de ICMS sem grupo no XML: " + i.taxSituation());
        };
        Element g = el(icms, group);
        el(g, "orig", i.origin());
        el(g, i.taxSituation().length() == 3 ? "CSOSN" : "CST", i.taxSituation());
        if ("00".equals(i.taxSituation()) || "20".equals(i.taxSituation())) {
            el(g, "modBC", 3); // valor da operação
            if ("20".equals(i.taxSituation())) {
                el(g, "pRedBC", rate(i.baseReduction()));
            }
            el(g, "vBC", money(i.base()));
            el(g, "pICMS", rate(i.rate()));
            el(g, "vICMS", money(i.amount()));
        } else if ("101".equals(i.taxSituation())) {
            el(g, "pCredSN", rate(i.creditRate()));
            el(g, "vCredICMSSN", money(i.credit()));
        }
    }

    private void interstateShare(Element g, InterstateShare s) {
        el(g, "vBCUFDest", money(s.base()));
        if (s.fund().signum() > 0) {
            el(g, "vBCFCPUFDest", money(s.base()));
            el(g, "pFCPUFDest", rate(s.fundRate()));
        }
        el(g, "pICMSUFDest", rate(s.destinationRate()));
        el(g, "pICMSInter", s.interstateRate().setScale(2, RoundingMode.HALF_UP).toPlainString());
        el(g, "pICMSInterPart", "100.00"); // desde 2019 a diferença toda é do destino
        if (s.fund().signum() > 0) {
            el(g, "vFCPUFDest", money(s.fund()));
        }
        el(g, "vICMSUFDest", money(s.value()));
        el(g, "vICMSUFRemet", "0.00");
    }

    private void contribution(Element parent, String tax, Contribution c) {
        if (c.taxed()) {
            Element g = el(parent, tax + "Aliq");
            el(g, "CST", c.taxSituation());
            el(g, "vBC", money(c.base()));
            el(g, "p" + tax, rate(c.rate()));
            el(g, "v" + tax, money(c.amount()));
        } else if (c.other()) {
            Element g = el(parent, tax + "Outr");
            el(g, "CST", c.taxSituation());
            el(g, "vBC", "0.00");
            el(g, "p" + tax, "0.00");
            el(g, "v" + tax, "0.00");
        } else {
            el(el(parent, tax + "NT"), "CST", c.taxSituation());
        }
    }

    /** No Simples vão as alíquotas efetivas da guia única (gTribSN) no lugar do grupo do regime regular. */
    private void ibsCbs(Element parent, IbsCbs t, boolean simplified) {
        el(parent, "CST", t.taxSituation());
        el(parent, "cClassTrib", t.taxClassification());
        if (!hasValues(t)) {
            return; // imunidade, isenção etc.: sem grupo de valores
        }
        if (simplified) {
            Element simplifiedGroup = el(parent, "gTribSN");
            Element ibs = el(simplifiedGroup, "gIBSSN");
            el(ibs, "pIBSSN", rate(t.ibsState().rate()));
            el(ibs, "vIBSSN", money(t.ibs()));
            Element cbs = el(simplifiedGroup, "gCBSSN");
            el(cbs, "pCBSSN", rate(t.cbs().rate()));
            el(cbs, "vCBSSN", money(t.cbs().amount()));
            return;
        }
        Element g = el(parent, "gIBSCBS");
        el(g, "vBC", money(t.base()));
        portion(el(g, "gIBSUF"), "IBSUF", t.ibsState());
        portion(el(g, "gIBSMun"), "IBSMun", t.ibsCity());
        el(g, "vIBS", money(t.ibs()));
        portion(el(g, "gCBS"), "CBS", t.cbs());
    }

    private void portion(Element g, String suffix, Portion p) {
        el(g, "p" + suffix, rate(p.rate()));
        if (p.reduction() != null && p.reduction().signum() > 0) {
            Element red = el(g, "gRed");
            el(red, "pRedAliq", rate(p.reduction()));
            el(red, "pAliqEfet", rate(p.effectiveRate()));
        }
        el(g, "v" + suffix, money(p.amount()));
    }

    private void totals(Element inf, PreparedInvoice n) {
        Element total = el(inf, "total");
        Element icmsTot = el(total, "ICMSTot");
        el(icmsTot, "vBC", sum(n, i -> i.icms().amount() == null ? null : i.icms().base()));
        el(icmsTot, "vICMS", sum(n, i -> i.icms().amount()));
        el(icmsTot, "vICMSDeson", "0.00");
        if (n.items().stream().anyMatch(i -> i.interstateShare() != null)) {
            el(icmsTot, "vFCPUFDest", sum(n, i -> i.interstateShare() == null ? null : i.interstateShare().fund()));
            el(icmsTot, "vICMSUFDest", sum(n, i -> i.interstateShare() == null ? null : i.interstateShare().value()));
            el(icmsTot, "vICMSUFRemet", "0.00");
        }
        for (String zero : new String[] {"vFCP", "vBCST", "vST", "vFCPST", "vFCPSTRet"}) {
            el(icmsTot, zero, "0.00");
        }
        el(icmsTot, "vProd", money(n.productsTotal()));
        for (String zero : new String[] {"vFrete", "vSeg", "vDesc", "vII", "vIPI", "vIPIDevol"}) {
            el(icmsTot, zero, "0.00");
        }
        el(icmsTot, "vPIS", n.taxLayout().pisCofins ? sum(n, i -> i.pis().amount()) : "0.00");
        el(icmsTot, "vCOFINS", n.taxLayout().pisCofins ? sum(n, i -> i.cofins().amount()) : "0.00");
        el(icmsTot, "vOutro", "0.00");
        el(icmsTot, "vNF", money(n.productsTotal()));

        if (!n.taxLayout().cbsIbs) {
            return;
        }
        Element tot = el(total, "IBSCBSTot");
        if (n.taxLayout() == TaxLayout.SIMPLIFIED) {
            el(tot, "vBCIBSCBS", "0.00");
            if (n.items().stream().anyMatch(i -> hasValues(i.ibsCbs()))) {
                Element simplifiedGroup = el(tot, "gTribSN");
                el(simplifiedGroup, "vIBSSN", sum(n, i -> i.ibsCbs().ibs()));
                el(simplifiedGroup, "vCBSSN", sum(n, i -> i.ibsCbs().cbs().amount()));
            }
            return;
        }
        el(tot, "vBCIBSCBS", sum(n, i -> i.ibsCbs().base()));
        Element gIbs = el(tot, "gIBS");
        Element stateGroup = el(gIbs, "gIBSUF");
        el(stateGroup, "vDif", "0.00");
        el(stateGroup, "vDevTrib", "0.00");
        el(stateGroup, "vIBSUF", sum(n, i -> i.ibsCbs().ibsState().amount()));
        Element cityGroup = el(gIbs, "gIBSMun");
        el(cityGroup, "vDif", "0.00");
        el(cityGroup, "vDevTrib", "0.00");
        el(cityGroup, "vIBSMun", sum(n, i -> i.ibsCbs().ibsCity().amount()));
        el(gIbs, "vIBS", sum(n, i -> i.ibsCbs().ibs()));
        el(gIbs, "vCredPres", "0.00");
        el(gIbs, "vCredPresCondSus", "0.00");
        Element gCbs = el(tot, "gCBS");
        el(gCbs, "vDif", "0.00");
        el(gCbs, "vDevTrib", "0.00");
        el(gCbs, "vCBS", sum(n, i -> i.ibsCbs().cbs().amount()));
        el(gCbs, "vCredPres", "0.00");
        el(gCbs, "vCredPresCondSus", "0.00");
        if (n.taxLayout().addedToTotal) {
            el(total, "vNFTot", money(n.payable()));
        }
    }

    private static boolean hasValues(IbsCbs t) {
        return t.base() != null && t.base().signum() != 0;
    }

    private static String sum(PreparedInvoice n, Function<Item, BigDecimal> field) {
        return money(n.sum(field));
    }

    static String money(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    static String rate(BigDecimal v) {
        BigDecimal s = v.stripTrailingZeros();
        int scale = Math.clamp(s.scale(), 2, 4);
        return v.setScale(scale, RoundingMode.HALF_UP).toPlainString();
    }

    static String quantity(BigDecimal v) {
        return v.setScale(4, RoundingMode.HALF_UP).toPlainString();
    }

    static String unitPrice(BigDecimal v) {
        BigDecimal s = v.stripTrailingZeros();
        int scale = Math.clamp(s.scale(), 2, 10);
        return v.setScale(scale, RoundingMode.HALF_UP).toPlainString();
    }

    private static Element el(Element parent, String name) {
        Element e = parent.getOwnerDocument().createElementNS(NS, name);
        parent.appendChild(e);
        return e;
    }

    private static Element el(Element parent, String name, Object text) {
        Element e = el(parent, name);
        e.setTextContent(String.valueOf(text));
        return e;
    }

    static Document newDocument() {
        try {
            var f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            return f.newDocumentBuilder().newDocument();
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException(e);
        }
    }
}
