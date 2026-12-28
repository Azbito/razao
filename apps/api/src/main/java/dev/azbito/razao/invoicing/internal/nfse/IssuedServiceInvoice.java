package dev.azbito.razao.invoicing.internal.nfse;

import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.amount;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.element;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.text;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;

import dev.azbito.razao.invoicing.internal.nfe.Xml;

import org.w3c.dom.Element;

/**
 * O que interessa da NFS-e que o sistema nacional devolveu.
 *
 * @param withheld  retenções somadas, inclusive o ISS retido
 * @param netAmount valor do serviço menos desconto e retenções, sem CBS e IBS
 */
public record IssuedServiceInvoice(String accessKey, String number, String declarationId, OffsetDateTime authorizedAt, BigDecimal iss,
                                   BigDecimal withheld, BigDecimal cbs, BigDecimal ibs, BigDecimal netAmount) {

    /** @throws IllegalArgumentException se não for uma NFS-e completa */
    public static IssuedServiceInvoice read(String xml) {
        Element inf = element(Xml.read(xml).getDocumentElement(), "infNFSe");
        Element declaration = element(inf, "DPS", "infDPS");
        if (inf == null || declaration == null || text(inf, "nNFSe") == null) {
            throw new IllegalArgumentException("A resposta não é uma NFS-e");
        }
        Element totals = element(inf, "IBSCBS", "totCIBS");
        return new IssuedServiceInvoice(inf.getAttribute("Id").replaceFirst("^NFS", ""), text(inf, "nNFSe"),
            declaration.getAttribute("Id"), time(text(inf, "dhProc")), amount(inf, "valores", "vISSQN"),
            amount(inf, "valores", "vTotalRet"), amount(totals, "gCBS", "vCBS"), amount(totals, "gIBS", "vIBSTot"),
            amount(inf, "valores", "vLiq"));
    }

    /**
     * Quando o cancelamento foi registrado.
     *
     * @throws IllegalArgumentException se o evento não for o cancelamento desta nota
     */
    public static OffsetDateTime cancelledAt(String eventXml, String accessKey) {
        Element event = element(Xml.read(eventXml).getDocumentElement(), "infEvento");
        Element request = element(event, "pedRegEvento", "infPedReg");
        if (request == null || !accessKey.equals(text(request, "chNFSe")) || element(request, "e" + DeclarationXml.CANCELLATION) == null) {
            throw new IllegalArgumentException("A resposta não é o cancelamento da NFS-e " + accessKey);
        }
        return time(text(event, "dhProc"));
    }

    private static OffsetDateTime time(String value) {
        try {
            return OffsetDateTime.parse(String.valueOf(value));
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Data ilegível na resposta: " + value, e);
        }
    }
}
