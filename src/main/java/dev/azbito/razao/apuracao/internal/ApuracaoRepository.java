package dev.azbito.razao.apuracao.internal;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface ApuracaoRepository extends JpaRepository<Apuracao, UUID> {

    Optional<Apuracao> findByEmpresaIdAndCompetencia(UUID empresaId, LocalDate competencia);

    /**
     * SELECT ... FOR UPDATE: listeners assíncronos podem processar duas notas da mesma empresa
     * ao mesmo tempo; o lock serializa a soma em vez de perder atualização.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Apuracao> findForUpdateByEmpresaIdAndCompetencia(UUID empresaId, LocalDate competencia);
}
