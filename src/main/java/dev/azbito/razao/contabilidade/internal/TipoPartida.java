package dev.azbito.razao.contabilidade.internal;

enum TipoPartida {
    /** Débito */
    D,
    /** Crédito */
    C;

    TipoPartida inverso() {
        return this == D ? C : D;
    }
}
