package dev.azbito.razao.invoicing.internal;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface InvoiceSettingsRepository extends JpaRepository<InvoiceSettings, UUID> {

    /**
     * SELECT ... FOR UPDATE: a numeração da NF-e é sequencial e sem buracos por empresa e série.
     * Duas emissões simultâneas da mesma empresa esperam uma pela outra; empresas diferentes não.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<InvoiceSettings> findForUpdateByCompanyId(UUID companyId);

    long countByDefaultProfileId(UUID profileId);
}
