package dev.azbito.razao.fiscal;

import java.time.LocalDate;
import java.time.YearMonth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Quando CBS e IBS passam a ser cobrados. Antes disso eles são calculados e destacados na nota, mas
 * não há o que recolher nem crédito a aproveitar.
 * <p>
 * A cobrança começa em 01/03/2027 (comunicado conjunto do Comitê Gestor do IBS e da Receita Federal
 * sobre o adiamento). Fica em configuração porque a data já mudou uma vez.
 */
@Component
public class CollectionCalendar {

    private final YearMonth start;

    public CollectionCalendar(@Value("${razao.fiscal.collection-start:2027-03}") YearMonth start) {
        this.start = start;
    }

    public YearMonth start() {
        return start;
    }

    public boolean collected(YearMonth period) {
        return !period.isBefore(start);
    }

    public boolean collected(LocalDate day) {
        return collected(YearMonth.from(day));
    }
}
