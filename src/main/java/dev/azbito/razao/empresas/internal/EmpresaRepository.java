package dev.azbito.razao.empresas.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Não filtra por escritório: o RLS do PostgreSQL já faz isso em todas as queries. */
interface EmpresaRepository extends JpaRepository<Empresa, UUID> {

    boolean existsByCnpj(String cnpj);

    List<Empresa> findAllByOrderByRazaoSocialAsc();
}
