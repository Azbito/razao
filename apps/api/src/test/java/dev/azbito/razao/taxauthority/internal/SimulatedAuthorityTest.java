package dev.azbito.razao.taxauthority.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.fiscal.AuthorityStatement;
import dev.azbito.razao.fiscal.OperationType;
import dev.azbito.razao.taxauthority.internal.AuthorityGateway.Order;
import dev.azbito.razao.taxauthority.internal.AuthorityGateway.Progress;
import dev.azbito.razao.taxauthority.internal.AuthorityRequest.Kind;
import org.junit.jupiter.api.Test;

/** A Receita simulada escreve no formato que o leitor de verdade entende. */
class SimulatedAuthorityTest {

    private static final YearMonth MARCH = YearMonth.of(2027, 3);
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2027-04-15T15:00:00Z"), ZoneOffset.UTC);
    private static final AuthorityStatement.Line PURCHASE = line("1".repeat(44), "40.00", "40.00", "0.00");
    private static final AuthorityStatement.Line SALE = line("2".repeat(44), "100.00", "0.00", "100.00");

    private final SimulatedAuthority authority = new SimulatedAuthority(new AuthorityStatement() {
        @Override
        public int replace(UUID companyId, OperationType type, Instant generatedAt, List<Line> lines) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Line> expected(UUID companyId, OperationType type) {
            return List.of(type == OperationType.SALE ? SALE : PURCHASE);
        }
    }, CLOCK);

    private static AuthorityStatement.Line line(String key, String assessed, String settled, String pending) {
        return new AuthorityStatement.Line(MARCH, "55", key, OffsetDateTime.parse("2027-03-10T13:00:00Z"), new BigDecimal(assessed),
            new BigDecimal(settled), new BigDecimal(pending));
    }

    private byte[] answer(Kind kind, YearMonth period, String amount) {
        String ticket = authority.open("token", new Order(kind, UUID.randomUUID(), "11222333", period,
            amount == null ? null : new BigDecimal(amount))).id();
        assertThat(authority.situation("token", ticket).progress()).isEqualTo(Progress.READY);
        return authority.download("token", ticket);
    }

    @Test
    void statementsComeBackAsTheyWent() {
        assertThat(AuthorityFiles.statement(answer(Kind.CREDITS, null, null)).lines()).usingRecursiveComparison()
            .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(List.of(PURCHASE));
        assertThat(AuthorityFiles.statement(answer(Kind.DEBITS, null, null)).lines()).usingRecursiveComparison()
            .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(List.of(SALE));
    }

    @Test
    void slipChargesDebitsMinusCredits() {
        assertThat(AuthorityFiles.slip(answer(Kind.PAYMENT_SLIP, MARCH, null)).total()).isEqualByComparingTo("60");
        assertThat(AuthorityFiles.slip(answer(Kind.PAYMENT_SLIP, MARCH, "10.00")).total()).isEqualByComparingTo("10");
        String nothingDue = authority.open("token", new Order(Kind.PAYMENT_SLIP, UUID.randomUUID(), "11222333", MARCH.plusMonths(1), null)).id();
        assertThat(authority.situation("token", nothingDue).errorCode()).isEqualTo("PA_SEM_SALDO_DEVEDOR");
    }

    @Test
    void dailyCheckRunsBetweenFiveAndSixTheNextMorning() {
        var lateNight = ZonedDateTime.of(2027, 4, 15, 23, 50, 0, 0, ZoneId.of("America/Sao_Paulo"));
        for (int i = 0; i < 50; i++) {
            var next = lateNight.plus(DailyCheck.untilTomorrow(lateNight.toInstant(), UUID.randomUUID()));
            assertThat(next.getDayOfMonth()).isEqualTo(16);
            assertThat(next.getHour()).isEqualTo(5);
        }
    }
}
