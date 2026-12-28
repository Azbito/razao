package dev.azbito.razao.fiscal.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.companies.TaxId;
import dev.azbito.razao.fiscal.AccessKey;
import dev.azbito.razao.fiscal.Counterparty;
import dev.azbito.razao.fiscal.OperationType;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;

/** O que dá para conferir antes de chamar a calculadora. Funções puras, testadas sem Spring. */
final class DocumentChecks {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private DocumentChecks() {
    }

    /** @return a outra parte, tirada da chave de acesso quando a compra não informa o fornecedor */
    static Counterparty check(NewTaxDocument d, CompanyInfo company, LocalDate today) {
        requireNotFuture(d, today);
        for (int i = 0; i < d.items().size(); i++) {
            if (d.items().get(i).taxBase().signum() < 0) {
                throw new BusinessRuleException(ErrorCode.FIS_017, i + 1).at("items[" + i + "].icms");
            }
        }
        requireCompetence(d);
        BigDecimal withheld = Objects.requireNonNullElse(d.federalWithheld(), BigDecimal.ZERO).add(d.issWithheld() ? d.iss() : BigDecimal.ZERO);
        if (withheld.compareTo(d.operationAmount()) > 0) {
            throw new BusinessRuleException(ErrorCode.FIS_031).at("federalWithheld");
        }
        Counterparty informed = informed(d.counterparty());
        Counterparty found = d.accessKey() == null || NewTaxDocument.SERVICE_INVOICE.equals(d.model())
            ? informed : fromKey(d, company, informed);
        if (d.type() == OperationType.PURCHASE && found.taxId() == null) {
            throw new BusinessRuleException(ErrorCode.FIS_011).at("counterparty.taxId");
        }
        return found;
    }

    static void requireNotFuture(NewTaxDocument d, LocalDate today) {
        LocalDate issuedOn = d.issuedAt().toLocalDate();
        if (issuedOn.isAfter(today)) {
            throw new BusinessRuleException(ErrorCode.FIS_009, DAY.format(issuedOn)).at("issuedAt");
        }
    }

    private static void requireCompetence(NewTaxDocument d) {
        if (d.competence() != null && (!NewTaxDocument.SERVICE_INVOICE.equals(d.model())
            || d.competence().isAfter(d.issuedAt().toLocalDate()))) {
            throw new BusinessRuleException(ErrorCode.FIS_030, DAY.format(d.competence())).at("competence");
        }
    }

    private static Counterparty informed(NewTaxDocument.Party party) {
        String taxId = party == null || party.taxId() == null || party.taxId().isBlank()
            ? null : TaxId.normalize(party.taxId());
        String name = party == null || party.name() == null || party.name().isBlank() ? null : party.name().strip();
        if (taxId != null && !TaxId.valid(taxId)) {
            throw new BusinessRuleException(ErrorCode.FIS_018, party.taxId()).at("counterparty.taxId");
        }
        return new Counterparty(taxId, name);
    }

    private static Counterparty fromKey(NewTaxDocument d, CompanyInfo company, Counterparty informed) {
        AccessKey key;
        try {
            key = new AccessKey(d.accessKey());
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException(ErrorCode.FIS_007, d.accessKey()).at("accessKey");
        }
        boolean issuedHere = key.issuer().equals(company.taxId());
        // Na compra, a nota pode ser da própria empresa (importação, produtor rural): aí o fornecedor vem informado.
        boolean issuerMatches = d.type() == OperationType.SALE
            ? issuedHere
            : issuedHere || informed.taxId() == null || informed.taxId().equals(key.issuer());
        boolean matches = issuerMatches
            && key.model().equals(d.model())
            && key.number().equals(d.number())
            && (d.series() == null || key.series().equals(d.series()))
            && key.period().equals(YearMonth.from(d.issuedAt()));
        if (!matches) {
            throw new BusinessRuleException(ErrorCode.FIS_008, "%s, série %s, emitida em %02d/%d por %s".formatted(
                key.number(), key.series(), key.period().getMonthValue(), key.period().getYear(), key.issuer())).at("accessKey");
        }
        String taxId = d.type() == OperationType.PURCHASE && !issuedHere ? key.issuer() : informed.taxId();
        return new Counterparty(taxId, Objects.requireNonNullElse(informed, new Counterparty(null, null)).name());
    }
}
