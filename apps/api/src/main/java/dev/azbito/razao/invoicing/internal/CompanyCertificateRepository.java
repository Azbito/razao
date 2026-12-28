package dev.azbito.razao.invoicing.internal;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface CompanyCertificateRepository extends JpaRepository<CompanyCertificate, UUID> {

    Optional<CompanyCertificate> findByTaxIdRoot(String taxIdRoot);
}
