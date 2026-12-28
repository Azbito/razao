package dev.azbito.razao.accounting.internal;

enum EntrySide {
    /** Débito */
    D,
    /** Crédito */
    C;

    EntrySide reversed() {
        return this == D ? C : D;
    }
}
