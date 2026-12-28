package dev.azbito.razao.companies;

/** Regime de apuração da empresa na Reforma Tributária do Consumo. */
public enum Regime {
    /** Regime regular de CBS/IBS. Usa a calculadora {@code calculator-rtc-regime-regular}. */
    REGULAR,
    /** Simples Nacional. Integração com {@code calculator-rtc-simplified-nacional} fica no roadmap. */
    SIMPLIFIED
}
