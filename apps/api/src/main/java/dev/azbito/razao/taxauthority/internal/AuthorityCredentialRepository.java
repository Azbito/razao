package dev.azbito.razao.taxauthority.internal;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface AuthorityCredentialRepository extends JpaRepository<AuthorityCredential, UUID> {

    Optional<AuthorityCredential> findByTaxIdRoot(String taxIdRoot);
}
