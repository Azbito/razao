package dev.azbito.razao.contabilidade.internal;

import static dev.azbito.razao.contabilidade.internal.NovaPartida.credito;
import static dev.azbito.razao.contabilidade.internal.NovaPartida.debito;
import static dev.azbito.razao.contabilidade.internal.PlanoDeContas.*;

import java.util.List;

import dev.azbito.razao.apuracao.ApuracaoFechada;
import dev.azbito.razao.fiscal.TipoOperacao;
import dev.azbito.razao.fiscal.TotaisTributos;

/**
 * Regras de contabilização automática. Funções puras, testadas sem Spring.
 * <p>
 * CBS e IBS são cobrados "por fora" e não cumulativos: na venda viram passivo (a recolher);
 * na compra viram ativo (a recuperar). O Imposto Seletivo não gera crédito: na compra entra
 * no custo da mercadoria.
 */
final class RegrasContabilizacao {

    private RegrasContabilizacao() {
    }

    static List<NovaPartida> documento(TipoOperacao tipo, TotaisTributos t) {
        return switch (tipo) {
            case SAIDA -> List.of(
                debito(CLIENTES, t.valorTotal()),
                credito(RECEITA_BRUTA, t.valorOperacao()),
                credito(IS_A_RECOLHER, t.impostoSeletivo()),
                credito(CBS_A_RECOLHER, t.cbs()),
                credito(IBS_A_RECOLHER, t.ibs()));
            case ENTRADA -> List.of(
                debito(MERCADORIAS, t.valorOperacao().add(t.impostoSeletivo())),
                debito(CBS_A_RECUPERAR, t.cbs()),
                debito(IBS_A_RECUPERAR, t.ibs()),
                credito(FORNECEDORES, t.valorTotal()));
        };
    }

    /** Compensação do débito com o crédito apurado no fechamento da competência. */
    static List<NovaPartida> fechamento(ApuracaoFechada a) {
        return List.of(
            debito(CBS_A_RECOLHER, a.cbsCompensada()),
            credito(CBS_A_RECUPERAR, a.cbsCompensada()),
            debito(IBS_A_RECOLHER, a.ibsCompensado()),
            credito(IBS_A_RECUPERAR, a.ibsCompensado()));
    }
}
