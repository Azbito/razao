package dev.azbito.razao.invoicing.internal;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.invoicing.internal.Invoice.Status;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

    /**
     * Rejeições que querem dizer "este número já é de outra nota na SEFAZ" (duplicidade, denegada,
     * cancelada, inutilizada). As outras deixam o número livre.
     */
    List<String> NUMBER_IS_TAKEN = List.of("110", "204", "205", "206", "218", "301", "302", "303", "539");

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from Invoice n where n.id = :id")
    Optional<Invoice> findForUpdate(UUID id);

    /** @param search já no formato de {@code like}, em minúsculas */
    @Query("""
        select n from Invoice n
         where n.companyId = :companyId and n.period = :period and n.status in :statuses
           and (cast(n.number as string) like :search escape '\\' or lower(n.recipientName) like :search escape '\\'
                or n.recipientTaxId like :search escape '\\' or n.accessKey like :search escape '\\')
         order by n.issuedAt desc, n.number desc, n.id
        """)
    Page<Invoice> search(UUID companyId, LocalDate period, Collection<Status> statuses, String search, Pageable page);

    /** Maior número que saiu da sequência: em uso ou já conhecido pela SEFAZ. */
    @Query("""
        select max(n.number) from Invoice n
         where n.companyId = :companyId and n.environment = :environment and n.series = :series
           and (n.status <> Status.REJECTED or n.statusCode in :taken)
        """)
    Optional<Integer> lastNumber(UUID companyId, Environment environment, int series, Collection<String> taken);

    default Optional<Integer> lastNumber(UUID companyId, Environment environment, int series) {
        return lastNumber(companyId, environment, series, NUMBER_IS_TAKEN);
    }

    /** Menor número de uma nota rejeitada que ninguém usou depois. Sem isso a sequência ficaria com buraco. */
    @Query("""
        select min(n.number) from Invoice n
         where n.companyId = :companyId and n.environment = :environment and n.series = :series and n.status = Status.REJECTED
           and not exists (select 1 from Invoice other
                            where other.companyId = n.companyId and other.environment = n.environment and other.series = n.series
                              and other.number = n.number and (other.status <> Status.REJECTED or other.statusCode in :taken))
        """)
    Optional<Integer> freeNumber(UUID companyId, Environment environment, int series, Collection<String> taken);

    @Query("""
        select count(n) from Invoice n
         where n.companyId in :companyIds and n.period = :period and n.environment = Environment.PRODUCTION
           and n.status in (Status.PENDING, Status.CANCELLING)
        """)
    long waiting(Collection<UUID> companyIds, LocalDate period);
}
