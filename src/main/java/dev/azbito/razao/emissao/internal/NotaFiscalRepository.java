package dev.azbito.razao.emissao.internal;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface NotaFiscalRepository extends JpaRepository<NotaFiscal, UUID> {

    List<NotaFiscal> findByEmpresaIdAndCompetenciaOrderByNumeroAsc(UUID empresaId, LocalDate competencia);

    @Query("select max(n.numero) from NotaFiscal n where n.empresaId = :empresaId and n.serie = :serie")
    Optional<Integer> ultimoNumero(UUID empresaId, int serie);
}
