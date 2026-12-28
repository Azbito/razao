package dev.azbito.razao.invoicing.internal;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface ServiceSettingsRepository extends JpaRepository<ServiceSettings, UUID> {

    /** SELECT ... FOR UPDATE: duas emissões da mesma empresa não pegam o mesmo número de declaração. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ServiceSettings> findForUpdateByCompanyId(UUID companyId);
}
