package dev.azbito.razao.accounting.internal;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.fiscal.OperationType;
import dev.azbito.razao.fiscal.PeriodGuard;
import dev.azbito.razao.fiscal.PurchaseCreditChanged;
import dev.azbito.razao.fiscal.TaxDocumentCancelled;
import dev.azbito.razao.fiscal.TaxDocumentRegistered;
import dev.azbito.razao.platform.clock.BusinessCalendar;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;
import dev.azbito.razao.platform.tenancy.TenantContext;
import dev.azbito.razao.platform.web.PageOf;
import dev.azbito.razao.taxperiod.TaxPeriodClosed;
import dev.azbito.razao.taxperiod.TaxPeriodReopened;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PostingService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final JournalEntryRepository entries;
    private final AccountRepository accounts;
    private final CompanyDirectory companies;
    private final PeriodGuard periods;
    private final BusinessCalendar calendar;

    PostingService(JournalEntryRepository entries, AccountRepository accounts, CompanyDirectory companies, PeriodGuard periods,
                   BusinessCalendar calendar) {
        this.entries = entries;
        this.accounts = accounts;
        this.companies = companies;
        this.periods = periods;
        this.calendar = calendar;
    }

    /** Idempotente: um documento gera no máximo um lançamento (unique em origin + origin_id). */
    @Transactional
    void postDocument(TaxDocumentRegistered e) {
        String memo = "%s NF %s%s".formatted(e.type() == OperationType.SALE ? "Venda" : "Compra", e.number(),
            e.counterparty().name() == null ? "" : ", " + e.counterparty().name());
        postFromSystem(e.tenantId(), e.companyId(), e.postedOn(), memo, EntryOrigin.TAX_DOCUMENT,
            e.documentId(), PostingRules.document(e, companies.require(e.companyId())));
    }

    @Transactional
    void postClosing(TaxPeriodClosed e) {
        PostingRules.closing(e).forEach((share, lines) ->
            postFromSystem(e.tenantId(), share.companyId(), e.period().atEndOfMonth(),
                "Compensação CBS/IBS - apuração " + e.period(), EntryOrigin.TAX_PERIOD, share.id(), lines));
        e.companies().forEach(share -> postFromSystem(e.tenantId(), share.companyId(), e.period().atEndOfMonth(),
            "Simples Nacional - guia de " + e.period(), EntryOrigin.SIMPLIFIED_TAX, share.id(),
            PostingRules.simplifiedTax(share)));
    }

    @Transactional
    void reverseClosing(TaxPeriodReopened e) {
        String reason = "mês reaberto: " + e.reason();
        PostingRules.closing(e.closing()).forEach((share, _) ->
            reverseFromSystem(EntryOrigin.TAX_PERIOD, share.id(), reason));
        e.closing().companies().stream().filter(share -> !PostingRules.simplifiedTax(share).isEmpty())
            .forEach(share -> reverseFromSystem(EntryOrigin.SIMPLIFIED_TAX, share.id(), reason));
    }

    @Transactional
    void reverseDocument(TaxDocumentCancelled e) {
        String reason = "documento cancelado: " + e.reason();
        reverseFromSystem(EntryOrigin.TAX_DOCUMENT, e.documentId(), reason);
        if (e.creditConfirmationId() != null) {
            reverseFromSystem(EntryOrigin.TAX_CREDIT, e.creditConfirmationId(), reason);
        }
    }

    @Transactional
    void postCredit(PurchaseCreditChanged e) {
        if (e.confirmed()) {
            postFromSystem(e.tenantId(), e.companyId(), e.on(), "Crédito confirmado da NF " + e.number(),
                EntryOrigin.TAX_CREDIT, e.confirmationId(), PostingRules.purchaseCredit(e));
        } else if (!PostingRules.purchaseCredit(e).isEmpty()) {
            reverseFromSystem(EntryOrigin.TAX_CREDIT, e.confirmationId(), "confirmação desfeita");
        }
    }

    private void postFromSystem(UUID tenantId, UUID companyId, LocalDate postedOn, String memo, EntryOrigin origin,
                                 UUID originId, List<EntryLine> lines) {
        if (lines.isEmpty() || entries.existsByOriginAndOriginId(origin, originId)) {
            return;
        }
        entries.save(JournalEntry.create(tenantId, companyId, postedOn, JournalEntry.truncate(memo), origin, originId, lines));
    }

    /**
     * Estorna o que o próprio sistema lançou, na data do original: o mês está aberto, porque só mês
     * aberto aceita cancelamento. Os eventos podem chegar fora de ordem; sem o original ainda, falha e
     * o outbox reenvia.
     */
    private void reverseFromSystem(EntryOrigin origin, UUID originId, String reason) {
        var original = entries.findByOriginAndOriginId(origin, originId)
            .orElseThrow(() -> new IllegalStateException("Lançamento %s %s ainda não chegou".formatted(origin, originId)));
        if (!entries.existsByOriginAndOriginId(EntryOrigin.REVERSAL, original.id())) {
            entries.save(original.reverse(original.postedOn(), reason));
        }
    }

    @Transactional
    JournalEntryView postManual(UUID companyId, LocalDate postedOn, String memo, List<EntryLine> lines) {
        companies.require(companyId);
        requireNotFuture(postedOn);
        periods.requireOpen(companyId, YearMonth.from(postedOn));
        requirePostableAccounts(lines);
        var entry = JournalEntry.create(TenantContext.require(), companyId, postedOn, memo,
            EntryOrigin.MANUAL, null, lines);
        return entries.save(entry).view();
    }

    /** Só lançamento manual. O que veio de documento, crédito ou fechamento se desfaz lá, para a apuração acompanhar. */
    @Transactional
    JournalEntryView reverse(UUID entryId, LocalDate postedOn, String reason) {
        var original = entries.findById(entryId)
            .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.CTB_001, entryId));
        switch (original.origin()) {
            case TAX_DOCUMENT -> throw new BusinessRuleException(ErrorCode.CTB_010, original.memo());
            case TAX_PERIOD, SIMPLIFIED_TAX -> throw new BusinessRuleException(ErrorCode.CTB_011);
            case TAX_CREDIT -> throw new BusinessRuleException(ErrorCode.CTB_013);
            case MANUAL, REVERSAL -> { }
        }
        if (entries.existsByOriginAndOriginId(EntryOrigin.REVERSAL, entryId)) {
            throw new BusinessRuleException(ErrorCode.CTB_007, entryId.toString());
        }
        if (postedOn.isBefore(original.postedOn())) {
            throw new BusinessRuleException(ErrorCode.CTB_012, DAY.format(original.postedOn())).at("postedOn");
        }
        requireNotFuture(postedOn);
        periods.requireOpen(original.companyId(), YearMonth.from(postedOn));
        return entries.save(original.reverse(postedOn, reason)).view();
    }

    private void requireNotFuture(LocalDate postedOn) {
        if (postedOn.isAfter(calendar.today())) {
            throw new BusinessRuleException(ErrorCode.CTB_014, DAY.format(postedOn)).at("postedOn");
        }
    }

    @Transactional(readOnly = true)
    PageOf<JournalEntryView> list(UUID companyId, LocalDate start, LocalDate end, String search, int page, int size) {
        companies.require(companyId);
        var ids = entries.search(companyId, start, end, PageOf.like(search), PageRequest.of(page, size));
        // Segunda consulta só com a página: juntar as partidas na primeira faria o banco devolver tudo.
        var byId = entries.findByIdIn(ids.getContent()).stream()
            .collect(Collectors.toMap(JournalEntry::id, Function.identity()));
        return PageOf.of(ids, id -> byId.get(id).view());
    }

    @Transactional(readOnly = true)
    JournalEntryView find(UUID id) {
        return entries.findById(id).map(JournalEntry::view)
            .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.CTB_001, id));
    }

    @Transactional(readOnly = true)
    List<Account.AccountView> chartOfAccounts() {
        return accounts.findAllByOrderByCodeAsc().stream().map(Account::view).toList();
    }

    private void requirePostableAccounts(List<EntryLine> lines) {
        var codes = new HashSet<String>();
        lines.forEach(p -> codes.add(p.account()));
        var found = accounts.findByCodeIn(codes);
        found.stream().filter(c -> !c.postable()).findFirst().ifPresent(c -> {
            throw new BusinessRuleException(ErrorCode.CTB_008, c.code());
        });
        found.forEach(c -> codes.remove(c.code()));
        if (!codes.isEmpty()) {
            throw new BusinessRuleException(ErrorCode.CTB_009, String.join(", ", new java.util.TreeSet<>(codes)));
        }
    }
}
