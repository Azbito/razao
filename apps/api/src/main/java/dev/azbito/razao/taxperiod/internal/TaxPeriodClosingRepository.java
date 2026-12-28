package dev.azbito.razao.taxperiod.internal;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface TaxPeriodClosingRepository extends JpaRepository<TaxPeriodClosing, UUID> {

    Optional<TaxPeriodClosing> findFirstByTaxIdRootAndStatusOrderByPeriodDesc(String taxIdRoot, TaxPeriodClosing.Status status);

    Optional<TaxPeriodClosing> findByTaxIdRootAndPeriodAndStatus(String taxIdRoot, LocalDate period, TaxPeriodClosing.Status status);

    /** Todos os fechamentos do mês, inclusive os reabertos, do mais novo para o mais antigo. */
    List<TaxPeriodClosing> findByTaxIdRootAndPeriodOrderByClosedAtDesc(String taxIdRoot, LocalDate period);
}
