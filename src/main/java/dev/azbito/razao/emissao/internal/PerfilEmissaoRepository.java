package dev.azbito.razao.emissao.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface PerfilEmissaoRepository extends JpaRepository<PerfilEmissao, UUID> {

    List<PerfilEmissao> findAllByOrderByNomeAsc();

    Optional<PerfilEmissao> findByPadraoTrue();

    /** RLS limita ao escritório da sessão. Roda antes de marcar outro perfil como padrão. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update PerfilEmissao p set p.padrao = false where p.padrao = true and p.id <> :manter")
    void desmarcarPadraoExceto(UUID manter);
}
