package dev.azbito.razao.invoicing.internal.nfse;

import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.add;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.addIfPresent;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.addMoney;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.addMoneyIfAny;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.addText;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.time;

import java.time.OffsetDateTime;

import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.invoicing.internal.nfse.ServiceDeclaration.Amounts;
import dev.azbito.razao.invoicing.internal.nfse.ServiceDeclaration.Customer;
import dev.azbito.razao.invoicing.internal.nfse.ServiceDeclaration.Provider;
import dev.azbito.razao.invoicing.internal.nfse.ServiceDeclaration.Regime;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Monta o XML da DPS e do pedido de cancelamento no leiaute 1.02 (Anexos I e II da NFS-e nacional). Não
 * decide valores: só escreve, na ordem do XSD, o que a {@link ServiceDeclaration} traz.
 */
public final class DeclarationXml {

    /** Elementos assinados. */
    public static final String DECLARATION = "infDPS";
    public static final String CANCELLATION_REQUEST = "infPedReg";
    /** Tipo do evento de cancelamento pedido por quem emitiu. */
    public static final String CANCELLATION = "101101";

    private static final int LAST_YEAR_OF_PIS_COFINS = 2026;

    private final String applicationVersion;

    /** @param applicationVersion até 20 caracteres */
    public DeclarationXml(String applicationVersion) {
        this.applicationVersion = applicationVersion;
    }

    public Document declaration(ServiceDeclaration d) {
        Element root = ServiceXml.root("DPS");
        Element inf = add(root, DECLARATION);
        inf.setAttribute("Id", d.id());
        add(inf, "tpAmb", d.environment().code);
        add(inf, "dhEmi", time(d.issuedAt()));
        add(inf, "verAplic", applicationVersion);
        add(inf, "serie", d.series());
        add(inf, "nDPS", d.number());
        add(inf, "dCompet", d.competence());
        add(inf, "tpEmit", 1); // quem emite é o prestador
        add(inf, "finNFSe", 0);
        add(inf, "cLocEmi", d.cityCode());
        provider(add(inf, "prest"), d.provider());
        customer(add(inf, "toma"), d.customer());
        add(inf, "indDest", 0); // o destinatário é o próprio cliente
        service(add(inf, "serv"), d);
        amounts(add(inf, "valores"), d);
        reform(add(inf, "IBSCBS"), d.service());
        return root.getOwnerDocument();
    }

    /** Nome e endereço não vão: o sistema nacional os busca no cadastro do CNPJ e recusa a nota que os traz. */
    private static void provider(Element prest, Provider p) {
        add(prest, "CNPJ", p.taxId());
        addIfPresent(prest, "IM", p.municipalRegistration());
        Element regime = add(prest, "regTrib");
        add(regime, "opSimpNac", p.regime().code);
        if (p.regime() == Regime.SIMPLIFIED) {
            add(regime, "regApTribSN", 1); // tributos federais e ISS dentro da guia única
        }
        add(regime, "regEspTrib", 0);
    }

    private static void customer(Element toma, Customer c) {
        add(toma, c.taxId().length() == 11 ? "CPF" : "CNPJ", c.taxId());
        addIfPresent(toma, "IM", c.municipalRegistration());
        addText(toma, "xNome", c.name(), 300);
        Element end = add(toma, "end");
        Element national = add(end, "endNac");
        add(national, "cMun", c.address().cityCode());
        add(national, "CEP", c.address().postalCode());
        addText(end, "xLgr", c.address().street(), 255);
        addText(end, "nro", c.address().number(), 60);
        addText(end, "xCpl", c.address().complement(), 156);
        addText(end, "xBairro", c.address().district(), 60);
        addIfPresent(toma, "fone", c.phone());
        addIfPresent(toma, "email", c.email());
    }

    private static void service(Element serv, ServiceDeclaration d) {
        add(add(serv, "locPrest"), "cLocPrestacao", "%07d".formatted(d.placeCityCode()));
        Element code = add(serv, "cServ");
        add(code, "cTribNac", d.service().listCode());
        addIfPresent(code, "cTribMun", d.service().cityServiceCode());
        add(code, "cNBS", d.service().code());
        addText(code, "xDescServ", d.service().description(), 2000);
        if (d.additionalInformation() != null && !d.additionalInformation().isBlank()) {
            addText(add(serv, "infoCompl"), "xInfComp", d.additionalInformation(), 2000);
        }
    }

    private static void amounts(Element values, ServiceDeclaration d) {
        Amounts a = d.amounts();
        addMoney(add(values, "vServPrest"), "vServ", a.amount());
        if (a.discount().signum() > 0) {
            addMoney(add(values, "vDescCondIncond"), "vDescIncond", a.discount());
        }
        Element taxes = add(values, "trib");
        Element city = add(taxes, "tribMun");
        add(city, "tribISSQN", 1);
        add(city, "tpRetISSQN", a.issWithheld() ? 2 : 1);
        if (a.issRate() != null) {
            addMoney(city, "pAliq", a.issRate());
        }
        if (a.contributions().add(a.socialSecurity()).add(a.incomeTax()).signum() > 0) {
            Element federal = add(taxes, "tribFed");
            if (a.contributions().signum() > 0) {
                Element contributions = add(federal, "piscofins");
                add(contributions, "CST", "00");
                // PIS, COFINS e CSLL retidos; de 2027 em diante só resta a CSLL.
                add(contributions, "tpRetPisCofins", d.competence().getYear() <= LAST_YEAR_OF_PIS_COFINS ? 3 : 8);
            }
            addMoneyIfAny(federal, "vRetCP", a.socialSecurity());
            addMoneyIfAny(federal, "vRetIRRF", a.incomeTax());
            addMoneyIfAny(federal, "vRetCSLL", a.contributions());
        }
        approximateTaxes(add(taxes, "totTrib"), d);
    }

    /** Cada regime informa os tributos aproximados de um jeito, e o sistema recusa o do outro. */
    private static void approximateTaxes(Element total, ServiceDeclaration d) {
        Amounts a = d.amounts();
        switch (d.provider().regime()) {
            case REGULAR -> {
                Element values = add(total, "vTotTrib");
                addMoney(values, "vTotTribFed", a.approximate().federal());
                addMoney(values, "vTotTribEst", a.approximate().state());
                addMoney(values, "vTotTribMun", a.approximate().city());
            }
            case SIMPLIFIED -> addMoney(total, "pTotTribSN", a.simplifiedRate());
            case MICRO_ENTREPRENEUR -> add(total, "indTotTrib", 0);
        }
    }

    private static void reform(Element group, ServiceDeclaration.Service s) {
        addIfPresent(group, "cIndOp", s.operationIndicator());
        Element tax = add(add(group, "valores"), "trib");
        add(tax, "CST", s.taxSituation());
        add(tax, "cClassTrib", s.taxClassification());
    }

    /** @param reasonCode 1 erro na emissão, 2 serviço não prestado, 9 outros */
    public Document cancellation(Environment environment, String accessKey, String taxId, String reasonCode, String reason,
                                 OffsetDateTime at) {
        Element root = ServiceXml.root("pedRegEvento");
        Element inf = add(root, CANCELLATION_REQUEST);
        inf.setAttribute("Id", "PRE" + accessKey + CANCELLATION);
        add(inf, "tpAmb", environment.code);
        add(inf, "verAplic", applicationVersion);
        add(inf, "dhEvento", time(at));
        add(inf, "CNPJAutor", taxId);
        add(inf, "chNFSe", accessKey);
        Element event = add(inf, "e" + CANCELLATION);
        add(event, "xDesc", "Cancelamento de NFS-e");
        add(event, "cMotivo", reasonCode);
        addText(event, "xMotivo", reason, 255);
        return root.getOwnerDocument();
    }
}
