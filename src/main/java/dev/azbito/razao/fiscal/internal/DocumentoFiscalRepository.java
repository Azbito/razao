package dev.azbito.razao.fiscal.internal;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface DocumentoFiscalRepository extends JpaRepository<DocumentoFiscal, UUID> {

    /** A mesma NF-e é saída de uma empresa e entrada de outra: unicidade é por empresa. */
    boolean existsByEmpresaIdAndChaveAcesso(UUID empresaId, String chaveAcesso);

    List<DocumentoFiscal> findByEmpresaIdAndCompetenciaOrderByEmitidoEmAsc(UUID empresaId, LocalDate competencia);
}
