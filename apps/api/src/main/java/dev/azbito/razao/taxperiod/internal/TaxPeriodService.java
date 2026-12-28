package dev.azbito.razao.taxperiod.internal;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.companies.Regime;
import dev.azbito.razao.fiscal.CollectionCalendar;
import dev.azbito.razao.fiscal.PendingInvoices;
import dev.azbito.razao.fiscal.TaxTotals;
import dev.azbito.razao.platform.clock.BusinessCalendar;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.tenancy.TenantContext;
import dev.azbito.razao.taxperiod.internal.TaxPeriodClosing.Status;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Apuração mensal de CBS e IBS por raiz de CNPJ (LC 214/2025, art. 42).
 * <p>
 * Mês aberto é sempre somado dos documentos, na hora: não há contador paralelo que possa atrasar ou
 * divergir. Os meses fecham em ordem, sem pular, e por isso o crédito que sobra chega ao mês
 * seguinte mesmo quando há meses sem movimento no meio.
 */
@Service
class TaxPeriodService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final TaxPeriodClosingRepository closings;
    private final TaxTotals totals;
    private final TaxPeriodLock lock;
    private final CompanyDirectory companies;
    private final CollectionCalendar collection;
    private final BusinessCalendar calendar;
    private final ApplicationEventPublisher events;
    private final List<PendingInvoices> pendingInvoices;

    TaxPeriodService(TaxPeriodClosingRepository closings, TaxTotals totals, TaxPeriodLock lock, CompanyDirectory companies,
                     CollectionCalendar collection, BusinessCalendar calendar, ApplicationEventPublisher events,
                     List<PendingInvoices> pendingInvoices) {
        this.closings = closings;
        this.totals = totals;
        this.lock = lock;
        this.companies = companies;
        this.collection = collection;
        this.calendar = calendar;
        this.events = events;
        this.pendingInvoices = pendingInvoices;
    }

    @Transactional(readOnly = true)
    TaxPeriodView find(UUID companyId, YearMonth period) {
        return view(new Group(companyId, companies.establishments(companyId)), period);
    }

    @Transactional
    TaxPeriodView close(UUID companyId, YearMonth period) {
        var group = new Group(companyId, companies.establishments(companyId));
        lock.exclusive(group.root());

        var last = lastClosed(group);
        if (last.filter(l -> !period.isAfter(l.period())).isPresent()) {
            throw new BusinessRuleException(ErrorCode.APU_002, period.toString());
        }
        if (!ended(period)) {
            throw new BusinessRuleException(ErrorCode.APU_005, period.toString(), DAY.format(period.plusMonths(1).atDay(1)));
        }
        previousOpen(group, last, period).ifPresent(previous -> {
            throw new BusinessRuleException(ErrorCode.APU_003, previous.toString());
        });

        pendingInvoices.forEach(p -> p.requireNone(group.ids(), period));
        var simplified = totals.simplified(group.ids(), period);
        if (!simplified.missingActivities().isEmpty()) {
            throw new BusinessRuleException(ErrorCode.APU_009, period.toString(), String.join(", ", simplified.missingActivities()));
        }
        var closing = TaxPeriodClosing.close(TenantContext.require(), group.root(), group.head().id(), period,
            balance(group, last, period), totals.pendingCredits(group.ids(), period), shares(group, period), simplified,
            calendar.now(), TenantContext.actor().name());
        closings.save(closing);
        events.publishEvent(closing.event());
        return view(group, period);
    }

    /** Só o último: o crédito que sobrou dele já entrou nos seguintes. */
    @Transactional
    TaxPeriodView reopen(UUID companyId, YearMonth period, String reason) {
        var group = new Group(companyId, companies.establishments(companyId));
        lock.exclusive(group.root());

        var closing = closings.findByTaxIdRootAndPeriodAndStatus(group.root(), period.atDay(1), Status.CLOSED)
            .orElseThrow(() -> new BusinessRuleException(ErrorCode.APU_007, period.toString()));
        lastClosed(group).filter(l -> !l.period().equals(period)).ifPresent(l -> {
            throw new BusinessRuleException(ErrorCode.APU_006, l.period().toString());
        });
        events.publishEvent(closing.reopen(reason, calendar.now(), TenantContext.actor().name()));
        closings.flush();
        return view(group, period);
    }

    private TaxPeriodView view(Group group, YearMonth period) {
        var last = lastClosed(group);
        var history = closings.findByTaxIdRootAndPeriodOrderByClosedAtDesc(group.root(), period.atDay(1));
        var closed = last.isPresent() && !period.isAfter(last.get().period());
        var closing = history.stream().filter(c -> c.view().status() == Status.CLOSED).findFirst();
        TaxBalance balance = closing.map(TaxPeriodClosing::balance).orElseGet(() -> closed
            // Mês sem movimento anterior ao primeiro fechamento.
            ? TaxBalance.of(TaxTotals.Totals.empty(null, period), collected(group, period), ZERO, ZERO)
            : balance(group, last, period));
        TaxTotals.Pending pending = closing.map(TaxPeriodClosing::pending).orElseGet(() -> totals.pendingCredits(group.ids(), period));
        var simplified = group.head().regime() == Regime.SIMPLIFIED ? totals.simplified(group.ids(), period) : null;
        var previous = closed ? Optional.<YearMonth>empty() : previousOpen(group, last, period);

        return new TaxPeriodView(group.companyId(), period, closed ? TaxPeriodView.Status.CLOSED : TaxPeriodView.Status.OPEN, balance.documents(),
            balance.debitCbs(), balance.creditCbs(), balance.carriedCbs(), balance.payableCbs(), balance.leftCbs(),
            balance.debitIbs(), balance.creditIbs(), balance.carriedIbs(), balance.payableIbs(), balance.leftIbs(),
            balance.selectiveTax(), closing.map(TaxPeriodClosing::closedAt).orElse(null), balance.collected(),
            balance.collected() ? BusinessCalendar.lastBusinessDay(period.plusMonths(1)) : null,
            pending.documents(), pending.cbs(), pending.ibs(),
            !closed && ended(period) && previous.isEmpty() && (simplified == null || simplified.missingActivities().isEmpty()),
            last.filter(l -> l.period().equals(period)).isPresent(),
            previous.orElse(null),
            simplified == null ? null : closing.map(TaxPeriodClosing::simplifiedTax).orElseGet(simplified::total),
            simplified == null || simplified.missingActivities().isEmpty() ? null : simplified.missingActivities(),
            group.establishments().size() > 1 ? companyViews(group, period) : null,
            history.stream().map(TaxPeriodClosing::view).toList());
    }

    private Optional<TaxPeriodClosing> lastClosed(Group group) {
        return closings.findFirstByTaxIdRootAndStatusOrderByPeriodDesc(group.root(), Status.CLOSED);
    }

    private boolean ended(YearMonth period) {
        return calendar.today().isAfter(period.atEndOfMonth());
    }

    /** O mês que falta fechar antes: o seguinte ao último fechado ou, sem nenhum, o primeiro com documento. */
    private Optional<YearMonth> previousOpen(Group group, Optional<TaxPeriodClosing> last, YearMonth period) {
        return last.map(l -> l.period().plusMonths(1))
            .or(() -> totals.firstPeriod(group.ids()))
            .filter(next -> next.isBefore(period));
    }

    /** Percorre os meses desde o último fechamento levando o crédito que sobra de um para o outro. */
    private TaxBalance balance(Group group, Optional<TaxPeriodClosing> last, YearMonth period) {
        BigDecimal carriedCbs = last.map(l -> l.balance().leftCbs()).orElse(ZERO);
        BigDecimal carriedIbs = last.map(l -> l.balance().leftIbs()).orElse(ZERO);
        YearMonth from = last.map(l -> l.period().plusMonths(1)).orElseGet(() -> totals.firstPeriod(group.ids()).orElse(period));
        if (from.isAfter(period)) {
            from = period;
        }
        TaxTotals.Totals current = TaxTotals.Totals.empty(null, period);
        for (var month : totals.byPeriod(group.ids(), from, period)) {
            if (month.period().equals(period)) {
                current = month;
            } else {
                var b = TaxBalance.of(month, collected(group, month.period()), carriedCbs, carriedIbs);
                if (b.collected()) {
                    carriedCbs = b.leftCbs();
                    carriedIbs = b.leftIbs();
                }
            }
        }
        return TaxBalance.of(current, collected(group, period), carriedCbs, carriedIbs);
    }

    /** No Simples a CBS e o IBS vão na guia única: não há débito e crédito a apurar. */
    private boolean collected(Group group, YearMonth period) {
        return collection.collected(period) && group.head().regime() == Regime.REGULAR;
    }

    /** A matriz entra sempre, mesmo sem movimento: é nela que a compensação é lançada. */
    private List<TaxTotals.Totals> shares(Group group, YearMonth period) {
        var found = totalsByCompany(group, period);
        return group.establishments().stream()
            .map(CompanyInfo::id)
            .filter(id -> found.containsKey(id) || id.equals(group.head().id()))
            .map(id -> found.getOrDefault(id, TaxTotals.Totals.empty(id, period)))
            .toList();
    }

    private List<TaxPeriodView.Company> companyViews(Group group, YearMonth period) {
        var found = totalsByCompany(group, period);
        return group.establishments().stream().map(c -> {
            var t = found.getOrDefault(c.id(), TaxTotals.Totals.empty(c.id(), period));
            return new TaxPeriodView.Company(c.id(), c.taxId(), c.legalName(), t.documents(), t.debitCbs(), t.creditCbs(),
                t.debitIbs(), t.creditIbs());
        }).toList();
    }

    private Map<UUID, TaxTotals.Totals> totalsByCompany(Group group, YearMonth period) {
        return totals.byCompany(group.ids(), period).stream()
            .collect(Collectors.toMap(TaxTotals.Totals::companyId, Function.identity()));
    }

    /** Os estabelecimentos da mesma raiz, com a matriz primeiro. */
    private record Group(UUID companyId, List<CompanyInfo> establishments) {

        String root() {
            return head().taxIdRoot();
        }

        CompanyInfo head() {
            return establishments.getFirst();
        }

        List<UUID> ids() {
            return establishments.stream().map(CompanyInfo::id).toList();
        }
    }

}
