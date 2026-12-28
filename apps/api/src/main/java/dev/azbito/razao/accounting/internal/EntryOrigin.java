package dev.azbito.razao.accounting.internal;

enum EntryOrigin {
    MANUAL,
    TAX_DOCUMENT,
    TAX_PERIOD,
    REVERSAL,
    /** Crédito de CBS/IBS de uma compra confirmado: sai de "a apropriar" para "a recuperar". */
    TAX_CREDIT,
    /** Guia única do Simples Nacional, lançada no fechamento do mês. */
    SIMPLIFIED_TAX
}
