package dev.azbito.razao.fiscal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

/**
 * O extrato da Receita Federal, nota a nota: as compras ({@code PURCHASE}, créditos) e as vendas
 * ({@code SALE}, débitos) que ela tem em nome da raiz do CNPJ.
 */
public interface AuthorityStatement {

    /**
     * Troca o extrato inteiro e confirma o crédito das compras que a Receita já liberou. Exige a
     * transação do chamador.
     *
     * @return quantos créditos foram confirmados agora
     */
    int replace(UUID companyId, OperationType type, Instant generatedAt, List<Line> lines);

    /** O que a Receita deveria mostrar, segundo as notas registradas aqui. Só a simulação usa. */
    List<Line> expected(UUID companyId, OperationType type);

    /**
     * @param model    modelo do documento (55, 65, 91...)
     * @param assessed CBS que a Receita apurou na nota
     * @param settled  na compra, crédito já liberado para uso; na venda, débito já pago
     * @param pending  na compra, crédito que ainda depende do pagamento do fornecedor; na venda, débito em aberto
     */
    record Line(YearMonth period, @Nullable String model, String accessKey, @Nullable OffsetDateTime issuedAt,
                BigDecimal assessed, BigDecimal settled, BigDecimal pending) {
    }
}
