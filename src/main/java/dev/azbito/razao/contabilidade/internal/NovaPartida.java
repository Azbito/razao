package dev.azbito.razao.contabilidade.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;

record NovaPartida(String conta, TipoPartida tipo, BigDecimal valor) {

    NovaPartida {
        valor = valor.setScale(2, RoundingMode.UNNECESSARY);
    }

    static NovaPartida debito(String conta, BigDecimal valor) {
        return new NovaPartida(conta, TipoPartida.D, valor);
    }

    static NovaPartida credito(String conta, BigDecimal valor) {
        return new NovaPartida(conta, TipoPartida.C, valor);
    }

    boolean zerada() {
        return valor.signum() == 0;
    }
}
