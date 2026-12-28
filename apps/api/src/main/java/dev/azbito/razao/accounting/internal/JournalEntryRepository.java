package dev.azbito.razao.accounting.internal;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface JournalEntryRepository extends JpaRepository<JournalEntry, UUID> {

    boolean existsByOriginAndOriginId(EntryOrigin origin, UUID originId);

    Optional<JournalEntry> findByOriginAndOriginId(EntryOrigin origin, UUID originId);

    /** @param search já no formato de {@code like}, em minúsculas */
    @Query("""
        select l.id from JournalEntry l
         where l.companyId = :companyId and l.postedOn between :from and :to and lower(l.memo) like :search escape '\\'
         order by l.postedOn, l.createdAt, l.id
        """)
    Page<UUID> search(UUID companyId, LocalDate from, LocalDate to, String search, Pageable page);

    @EntityGraph(attributePaths = "lines")
    List<JournalEntry> findByIdIn(Collection<UUID> ids);
}
