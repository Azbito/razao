package dev.azbito.razao.fiscal;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

/** O que o módulo fiscal oferece para quem emite notas. */
public interface TaxDocumentService {

    /**
     * Calcula CBS/IBS/IS na calculadora da Receita sem gravar nada. Chamada HTTP: não deve
     * acontecer dentro de transação.
     *
     * @throws dev.azbito.razao.platform.errors.BusinessRuleException FIS-002 (rejeitado)
     * @throws dev.azbito.razao.platform.errors.UnavailableDependencyException FIS-003
     */
    CalculatedTaxes calculate(UUID companyId, OffsetDateTime issuedAt, List<TaxableItem> items);

    /**
     * Registra a nota como documento de saída, reaproveitando o cálculo, e publica
     * {@link TaxDocumentRegistered}. Exige a transação do chamador: a nota autorizada e o
     * documento fiscal são gravados juntos.
     *
     * @return ID do documento fiscal
     */
    UUID registerIssuedSale(UUID companyId, IssuedInvoice invoice);

    /**
     * Registra a NFS-e que o sistema nacional autorizou para esta empresa, com os valores que ela traz.
     * Exige a transação do chamador, como {@link #registerIssuedSale}.
     *
     * @param authorizedXml a {@code NFSe} assinada
     * @param activityCode  atividade do Simples Nacional, que o leiaute ainda não traz; nula no regime regular
     * @return ID do documento fiscal
     */
    UUID registerIssuedServiceInvoice(UUID companyId, String authorizedXml, @Nullable String activityCode);

    /**
     * Alíquota efetiva da guia única que o contador informou para o mês, em percentual. Vazia se a empresa
     * não é do Simples ou se o mês ainda não tem alíquota.
     */
    Optional<BigDecimal> simplifiedRate(UUID companyId, YearMonth period, String activityCode);

    /** Já existe venda ativa registrada com esta série e este número de NF-e? */
    boolean saleNumberTaken(UUID companyId, String series, String number);

    /** O documento pode ser cancelado agora? Chame antes de cancelar na SEFAZ, que não tem volta. */
    void requireCancellable(UUID documentId);

    /** Cancela o documento de uma nota já cancelada na SEFAZ. Exige a transação do chamador. */
    void cancelIssued(UUID documentId, String reason);
}
