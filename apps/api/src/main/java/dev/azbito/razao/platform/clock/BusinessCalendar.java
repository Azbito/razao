package dev.azbito.razao.platform.clock;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Set;

import org.springframework.stereotype.Component;

/** Data de hoje no Brasil e dias úteis bancários (feriados nacionais, carnaval, Sexta-feira Santa e Corpus Christi). */
@Component
public class BusinessCalendar {

    public static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");

    private static final Set<MonthDay> FIXED_HOLIDAYS = Set.of(
        MonthDay.of(1, 1), MonthDay.of(4, 21), MonthDay.of(5, 1), MonthDay.of(9, 7), MonthDay.of(10, 12),
        MonthDay.of(11, 2), MonthDay.of(11, 15), MonthDay.of(11, 20), MonthDay.of(12, 25));

    private final Clock clock;

    public BusinessCalendar(Clock clock) {
        this.clock = clock;
    }

    /** Agora, no relógio do sistema (que nos testes pode estar adiantado). */
    public Instant now() {
        return clock.instant();
    }

    public LocalDate today() {
        return LocalDate.now(clock.withZone(ZONE));
    }

    /** Dia de lançar algo num mês: hoje, se ele ainda corre; senão, o último dia dele. */
    public LocalDate postingDay(YearMonth period) {
        LocalDate today = today();
        return YearMonth.from(today).equals(period) ? today : period.atEndOfMonth();
    }

    public static LocalDate lastBusinessDay(YearMonth month) {
        LocalDate day = month.atEndOfMonth();
        while (!isBusinessDay(day)) {
            day = day.minusDays(1);
        }
        return day;
    }

    public static boolean isBusinessDay(LocalDate day) {
        if (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY
            || FIXED_HOLIDAYS.contains(MonthDay.from(day))) {
            return false;
        }
        LocalDate easter = easter(day.getYear());
        return !day.equals(easter.minusDays(48)) && !day.equals(easter.minusDays(47))
            && !day.equals(easter.minusDays(2)) && !day.equals(easter.plusDays(60));
    }

    /** Algoritmo de Meeus para a Páscoa no calendário gregoriano. */
    static LocalDate easter(int year) {
        int a = year % 19;
        int b = year / 100;
        int c = year % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int n = h + l - 7 * m + 114;
        return LocalDate.of(year, n / 31, n % 31 + 1);
    }
}
