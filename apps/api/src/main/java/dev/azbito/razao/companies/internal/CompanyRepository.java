package dev.azbito.razao.companies.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Não filtra por escritório: o RLS do PostgreSQL já faz isso em todas as queries. */
interface CompanyRepository extends JpaRepository<Company, UUID> {

    boolean existsByTaxId(String taxId);

    List<Company> findAllByOrderByLegalNameAsc();

    /** Estabelecimentos da mesma raiz. O número de ordem vem logo depois dela: a matriz (0001) sai primeiro. */
    List<Company> findByTaxIdStartingWithOrderByTaxIdAsc(String root);
}
