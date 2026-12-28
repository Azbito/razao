package dev.azbito.razao.fiscal;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import dev.azbito.razao.platform.messaging.Topics;
import org.springframework.modulith.events.Externalized;

/**
 * Documento fiscal registrado com os tributos calculados pela calculadora da Receita.
 * <p>
 * Publicado na mesma transação que grava o documento (outbox do Spring Modulith): ou os dois
 * acontecem, ou nenhum. A contabilidade consome de forma assíncrona, e o evento também vai para o
 * Kafka, com o ID da empresa como chave para manter a ordem por empresa.
 *
 * @param postedOn      data do lançamento contábil: a da emissão ou, na compra que chegou depois do mês
 *                      fechado, o primeiro dia do mês seguinte
 * @param taxesDue      falso no período de teste: CBS, IBS e IS são só informativos
 * @param creditPending a compra tem crédito de CBS/IBS aguardando confirmação
 * @param service       documento só de serviços (itens com NBS)
 */
@Externalized(Topics.TAX_DOCUMENT_REGISTERED + "::#{#this.companyId().toString()}")
public record TaxDocumentRegistered(
    UUID documentId,
    UUID tenantId,
    UUID companyId,
    OperationType type,
    String number,
    LocalDate issuedOn,
    YearMonth period,
    DocumentTaxes totals,
    boolean simulatedCalculation,
    LocalDate postedOn,
    DocumentAmounts amounts,
    Counterparty counterparty,
    boolean taxesDue,
    boolean creditPending,
    boolean service) {
}
