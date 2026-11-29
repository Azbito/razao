package dev.azbito.razao.empresas;

/** Regime de apuração da empresa na Reforma Tributária do Consumo. */
public enum Regime {
    /** Regime regular de CBS/IBS. Usa a calculadora {@code calculadora-rtc-regime-regular}. */
    REGULAR,
    /** Simples Nacional. Integração com {@code calculadora-rtc-simples-nacional} fica no roadmap. */
    SIMPLES_NACIONAL
}
