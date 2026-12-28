package dev.azbito.razao.accounting.internal;

/**
 * Contas usadas na contabilização automática. O plano completo fica na tabela {@code account}
 * (migrations V2, V7 e V11). É um plano didático e simplificado: em produção cada escritório
 * parametriza o seu, e um contador precisa validar o mapeamento.
 */
final class ChartOfAccounts {

    static final String RECEIVABLES = "1.1.2.01";
    static final String INVENTORY = "1.1.3.01";
    static final String CBS_RECOVERABLE = "1.1.4.01";
    static final String IBS_RECOVERABLE = "1.1.4.02";
    static final String CBS_PENDING_CREDIT = "1.1.4.03";
    static final String IBS_PENDING_CREDIT = "1.1.4.04";
    static final String ICMS_RECOVERABLE = "1.1.4.05";
    static final String PIS_RECOVERABLE = "1.1.4.06";
    static final String COFINS_RECOVERABLE = "1.1.4.07";
    static final String FEDERAL_WITHHELD_RECOVERABLE = "1.1.4.08";
    static final String BRANCH_CLEARING = "1.1.5.01";

    static final String SUPPLIERS = "2.1.1.01";
    static final String CBS_PAYABLE = "2.1.3.01";
    static final String IBS_PAYABLE = "2.1.3.02";
    static final String SELECTIVE_TAX_PAYABLE = "2.1.3.03";
    static final String ICMS_PAYABLE = "2.1.3.04";
    static final String PIS_PAYABLE = "2.1.3.05";
    static final String COFINS_PAYABLE = "2.1.3.06";
    static final String IPI_PAYABLE = "2.1.3.07";
    static final String ICMS_ST_PAYABLE = "2.1.3.08";
    static final String SIMPLIFIED_PAYABLE = "2.1.3.09";
    static final String ISS_PAYABLE = "2.1.3.10";
    static final String ISS_WITHHELD_PAYABLE = "2.1.3.11";
    static final String FEDERAL_WITHHELD_PAYABLE = "2.1.3.12";

    static final String GROSS_REVENUE = "3.1.1.01";
    static final String SERVICE_REVENUE = "3.1.1.02";
    static final String ICMS_ON_SALES = "3.2.1.01";
    static final String PIS_ON_SALES = "3.2.1.02";
    static final String COFINS_ON_SALES = "3.2.1.03";
    static final String SIMPLIFIED_ON_SALES = "3.2.1.04";
    static final String ISS_ON_SERVICES = "3.2.1.05";

    static final String THIRD_PARTY_SERVICES = "4.1.1.03";

    private ChartOfAccounts() {
    }
}
