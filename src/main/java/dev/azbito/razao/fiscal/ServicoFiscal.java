package dev.azbito.razao.fiscal;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** O que o módulo fiscal oferece para quem emite notas. */
public interface ServicoFiscal {

    /**
     * Calcula CBS/IBS/IS na calculadora da Receita sem gravar nada. Chamada HTTP: não deve
     * acontecer dentro de transação.
     *
     * @throws dev.azbito.razao.plataforma.erros.RegraDeNegocioException FIS-002 (rejeitado) ou FIS-005 (Simples)
     * @throws dev.azbito.razao.plataforma.erros.DependenciaIndisponivelException FIS-003
     */
    TributosCalculados calcular(UUID empresaId, OffsetDateTime emitidaEm, List<ItemTributavel> itens);

    /**
     * Registra a nota como documento de saída, reaproveitando o cálculo, e publica
     * {@link DocumentoFiscalRegistrado}. Exige a transação do chamador: a nota autorizada e o
     * documento fiscal são gravados juntos.
     *
     * @return ID do documento fiscal
     */
    UUID registrarSaidaEmitida(UUID empresaId, NotaEmitida nota);
}
