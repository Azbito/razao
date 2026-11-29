package dev.azbito.razao.contabilidade.internal;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

interface ContaRepository extends JpaRepository<Conta, String> {

    List<Conta> findAllByOrderByCodigoAsc();

    List<Conta> findByCodigoIn(Collection<String> codigos);
}
