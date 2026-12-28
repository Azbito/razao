package dev.azbito.razao.platform.clock;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BusinessCalendarTest {

    /** Vencimento da CBS e do IBS: último dia útil do mês seguinte ao da apuração. */
    @ParameterizedTest
    @CsvSource({
        "2027-04, 2027-04-30", // sexta
        "2027-05, 2027-05-31", // segunda
        "2027-10, 2027-10-29", // dia 31 é domingo
        "2028-04, 2028-04-28", // dias 29 e 30 são fim de semana
        "2029-03, 2029-03-29"  // dia 30 é Sexta-feira Santa e 31 é sábado
    })
    void lastBusinessDaySkipsWeekendsAndHolidays(YearMonth month, LocalDate expected) {
        assertThat(BusinessCalendar.lastBusinessDay(month)).isEqualTo(expected);
    }
}
