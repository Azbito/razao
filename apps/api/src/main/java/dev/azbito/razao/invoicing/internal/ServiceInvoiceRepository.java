package dev.azbito.razao.invoicing.internal;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.invoicing.internal.ServiceInvoice.Status;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface ServiceInvoiceRepository extends JpaRepository<ServiceInvoice, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from ServiceInvoice n where n.id = :id")
    Optional<ServiceInvoice> findForUpdate(UUID id);

    /** @param search já no formato de {@code like}, em minúsculas */
    @Query("""
        select n from ServiceInvoice n
         where n.companyId = :companyId and n.period = :period and n.status in :statuses
           and (n.number like :search escape '\\' or cast(n.declarationNumber as string) like :search escape '\\'
                or lower(n.customerName) like :search escape '\\' or n.customerTaxId like :search escape '\\'
                or n.accessKey like :search escape '\\')
         order by n.issuedAt desc, n.declarationNumber desc, n.id
        """)
    Page<ServiceInvoice> search(UUID companyId, LocalDate period, Collection<Status> statuses, String search, Pageable page);

    @Query("""
        select max(n.declarationNumber) from ServiceInvoice n
         where n.companyId = :companyId and n.environment = :environment and n.series = :series
        """)
    Optional<Long> lastNumber(UUID companyId, Environment environment, int series);

    @Query("""
        select count(n) from ServiceInvoice n
         where n.companyId in :companyIds and n.period = :period and n.environment = Environment.PRODUCTION
           and n.status in (Status.PENDING, Status.CANCELLING)
        """)
    long waiting(Collection<UUID> companyIds, LocalDate period);
}
