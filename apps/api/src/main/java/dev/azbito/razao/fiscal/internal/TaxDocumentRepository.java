package dev.azbito.razao.fiscal.internal;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.fiscal.OperationType;
import dev.azbito.razao.fiscal.internal.TaxDocument.CreditStatus;
import dev.azbito.razao.fiscal.internal.TaxDocument.Status;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface TaxDocumentRepository extends JpaRepository<TaxDocument, UUID> {

    /** A mesma NF-e é saída de uma empresa e entrada de outra: unicidade é por empresa. */
    boolean existsByCompanyIdAndAccessKeyAndStatus(UUID companyId, String accessKey, Status status);

    Optional<TaxDocument> findFirstByCompanyIdAndAccessKeyOrderByCreatedAtDesc(UUID companyId, String accessKey);

    /** Mesma regra do índice {@code uk_document_number}. */
    @Query("""
        select count(d) > 0 from TaxDocument d
         where d.companyId = :companyId and d.type = :type and d.model = :model and d.number = :number
           and coalesce(d.series, '') = :series and d.status = Status.ACTIVE
           and (:supplier = '' or coalesce(d.counterpartyTaxId, '') = :supplier)
        """)
    boolean existsNumber(UUID companyId, OperationType type, String model, String series, String number, String supplier);

    /** @param search já no formato de {@code like}, em minúsculas */
    @Query("""
        select d from TaxDocument d
         where d.companyId = :companyId and d.period = :period and d.type in :types and d.status in :statuses
           and (lower(d.number) like :search escape '\\' or lower(coalesce(d.counterpartyName, '')) like :search escape '\\'
                or coalesce(d.counterpartyTaxId, '') like :search escape '\\' or coalesce(d.accessKey, '') like :search escape '\\')
         order by d.issuedAt, d.id
        """)
    Page<TaxDocument> search(UUID companyId, LocalDate period, Collection<OperationType> types, Collection<Status> statuses,
                                 String search, Pageable page);

    Page<TaxDocument> findByCompanyIdInAndStatusAndCreditStatusOrderByIssuedAtAscIdAsc(
        Collection<UUID> companyIds, Status status, CreditStatus creditStatus, Pageable page);

    List<TaxDocument> findByCompanyIdAndIdIn(UUID companyId, Collection<UUID> ids);
}
