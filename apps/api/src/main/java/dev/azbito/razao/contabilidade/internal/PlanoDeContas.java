package dev.azbito.razao.contabilidade.internal;

/**
 * Contas usadas na contabilização automática. O plano completo fica na tabela {@code conta}
 * (migration V2). É um plano didático e simplificado: em produção cada escritório
 * parametriza o seu, e um contador precisa validar o mapeamento.
 */
final class PlanoDeContas {

    static final String CLIENTES = "1.1.2.01";
    static final String MERCADORIAS = "1.1.3.01";
    static final String CBS_A_RECUPERAR = "1.1.4.01";
    static final String IBS_A_RECUPERAR = "1.1.4.02";

    static final String FORNECEDORES = "2.1.1.01";
    static final String CBS_A_RECOLHER = "2.1.3.01";
    static final String IBS_A_RECOLHER = "2.1.3.02";
    static final String IS_A_RECOLHER = "2.1.3.03";

    static final String RECEITA_BRUTA = "3.1.1.01";

    private PlanoDeContas() {
    }
}
