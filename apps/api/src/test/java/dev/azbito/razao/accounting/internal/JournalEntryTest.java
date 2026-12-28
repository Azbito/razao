package dev.azbito.razao.accounting.internal;

import static dev.azbito.razao.accounting.internal.EntryLine.credit;
import static dev.azbito.razao.accounting.internal.EntryLine.debit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;

import org.junit.jupiter.api.Test;

class JournalEntryTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID COMPANY = UUID.randomUUID();
    private static final LocalDate TODAY = LocalDate.of(2027, 3, 10);

    @Test
    void balancedEntryIsAccepted() {
        var l = JournalEntry.create(TENANT, COMPANY, TODAY, "Venda", EntryOrigin.MANUAL, null, List.of(
            debit("1.1.2.01", new BigDecimal("110.00")),
            credit("3.1.1.01", new BigDecimal("100.00")),
            credit("2.1.3.01", new BigDecimal("10.00"))));

        assertThat(l.lines()).hasSize(3);
        assertThat(l.isNew()).isTrue();
    }

    @Test
    void unbalancedEntryIsRefused() {
        assertThatThrownBy(() -> JournalEntry.create(TENANT, COMPANY, TODAY, "Erro", EntryOrigin.MANUAL, null, List.of(
                debit("1.1.2.01", new BigDecimal("100.00")),
                credit("3.1.1.01", new BigDecimal("99.99")))))
            .isInstanceOfSatisfying(BusinessRuleException.class, e -> {
                assertThat(e.code()).isEqualTo(ErrorCode.CTB_002);
                assertThat(e.arguments()).containsExactly("100.00", "99.99");
            });
    }

    @Test
    void zeroLinesAreDropped() {
        var l = JournalEntry.create(TENANT, COMPANY, TODAY, "Venda sem IS", EntryOrigin.MANUAL, null, List.of(
            debit("1.1.2.01", new BigDecimal("100.00")),
            credit("3.1.1.01", new BigDecimal("100.00")),
            credit("2.1.3.03", BigDecimal.ZERO)));

        assertThat(l.lines()).hasSize(2);
    }

    @Test
    void needsDebitAndCredit() {
        assertThatThrownBy(() -> JournalEntry.create(TENANT, COMPANY, TODAY, "Só débito", EntryOrigin.MANUAL, null, List.of(
                debit("1.1.1.01", new BigDecimal("10.00")),
                debit("1.1.1.02", new BigDecimal("10.00")))))
            .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void reversalInvertsLinesAndPointsToTheOriginal() {
        var original = JournalEntry.create(TENANT, COMPANY, TODAY, "Venda", EntryOrigin.MANUAL, null, List.of(
            debit("1.1.2.01", new BigDecimal("50.00")),
            credit("3.1.1.01", new BigDecimal("50.00"))));

        var reversal = original.reverse(TODAY.plusDays(1), "valor errado");
        var view = reversal.view();

        assertThat(view.origin()).isEqualTo(EntryOrigin.REVERSAL);
        assertThat(view.memo()).isEqualTo("Estorno de Venda (%1$td/%1$tm/%1$tY): valor errado".formatted(TODAY));
        assertThat(view.originId()).isEqualTo(original.id());
        assertThat(view.lines())
            .extracting(JournalEntryView.LineView::account, JournalEntryView.LineView::side)
            .containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple("1.1.2.01", EntrySide.C),
                org.assertj.core.groups.Tuple.tuple("3.1.1.01", EntrySide.D));
    }

    @Test
    void reversalMemoFitsTheColumnWithoutCuttingTheReason() {
        var original = JournalEntry.create(TENANT, COMPANY, TODAY, "h".repeat(500), EntryOrigin.MANUAL, null, List.of(
            debit("1.1.2.01", new BigDecimal("50.00")),
            credit("3.1.1.01", new BigDecimal("50.00"))));
        String reason = "m".repeat(400);

        assertThat(original.reverse(TODAY, reason).view().memo())
            .hasSize(JournalEntry.MEMO_SIZE).contains("h… (").endsWith(": " + reason);
    }

    @Test
    void reversalCannotBeReversed() {
        var original = JournalEntry.create(TENANT, COMPANY, TODAY, "Venda", EntryOrigin.MANUAL, null, List.of(
            debit("1.1.2.01", new BigDecimal("50.00")),
            credit("3.1.1.01", new BigDecimal("50.00"))));
        var reversal = original.reverse(TODAY, "x");

        assertThatThrownBy(() -> reversal.reverse(TODAY, "y"))
            .isInstanceOfSatisfying(BusinessRuleException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CTB_006));
    }
}
