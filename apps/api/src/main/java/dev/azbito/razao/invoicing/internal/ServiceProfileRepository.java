package dev.azbito.razao.invoicing.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface ServiceProfileRepository extends JpaRepository<ServiceProfile, UUID> {

    List<ServiceProfile> findAllByOrderByNameAsc();

    Optional<ServiceProfile> findByNameIgnoreCase(String name);
}
