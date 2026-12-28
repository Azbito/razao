package dev.azbito.razao.taxauthority.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface AuthorityRequestRepository extends JpaRepository<AuthorityRequest, UUID> {

    List<AuthorityRequest> findTop20ByTaxIdRootOrderByRequestedAtDescIdAsc(String taxIdRoot);

    /** Pedido igual que ainda não voltou. */
    @Query("""
        select r from AuthorityRequest r
         where r.taxIdRoot = :root and r.kind = :kind and r.status in (Status.REQUESTED, Status.WAITING)
           and (cast(:period as LocalDate) is null or r.period = :period)
        """)
    Optional<AuthorityRequest> findRunning(String root, AuthorityRequest.Kind kind, @Nullable LocalDate period);

    /** Os que chegaram à Receita: é o que ela conta na cota. */
    long countByTaxIdRootAndKindAndTicketNotNullAndRequestedAtGreaterThanEqual(String taxIdRoot, AuthorityRequest.Kind kind, Instant since);
}
