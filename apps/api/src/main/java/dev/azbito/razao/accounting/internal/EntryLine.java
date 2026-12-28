package dev.azbito.razao.accounting.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;

record EntryLine(String account, EntrySide side, BigDecimal amount) {

    EntryLine {
        amount = amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    static EntryLine debit(String account, BigDecimal amount) {
        return new EntryLine(account, EntrySide.D, amount);
    }

    static EntryLine credit(String account, BigDecimal amount) {
        return new EntryLine(account, EntrySide.C, amount);
    }

    boolean zero() {
        return amount.signum() == 0;
    }
}
