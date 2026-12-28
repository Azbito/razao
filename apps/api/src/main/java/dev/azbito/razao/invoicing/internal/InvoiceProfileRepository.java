package dev.azbito.razao.invoicing.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface InvoiceProfileRepository extends JpaRepository<InvoiceProfile, UUID> {

    List<InvoiceProfile> findAllByOrderByNameAsc();

    Optional<InvoiceProfile> findByOfficeDefaultTrue();

    /** RLS limita ao escritório da sessão. Roda antes de marcar outro perfil como padrão. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update InvoiceProfile p set p.officeDefault = false where p.officeDefault = true and p.id <> :keep")
    void clearDefaultExcept(UUID keep);
}
