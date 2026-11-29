package dev.azbito.razao.contabilidade.internal;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

interface LancamentoRepository extends JpaRepository<Lancamento, UUID> {

    boolean existsByOrigemAndOrigemId(OrigemLancamento origem, UUID origemId);

    @EntityGraph(attributePaths = "partidas")
    List<Lancamento> findByEmpresaIdAndDataBetweenOrderByDataAscCriadoEmAsc(UUID empresaId, LocalDate inicio, LocalDate fim);
}
