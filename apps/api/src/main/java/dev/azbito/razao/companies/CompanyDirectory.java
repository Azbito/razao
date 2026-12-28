package dev.azbito.razao.companies;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;

/** Porta de leitura que os outros módulos usam. Respeita o escritório atual (RLS). */
public interface CompanyDirectory {

    Optional<CompanyInfo> find(UUID companyId);

    /** Todos os estabelecimentos da mesma raiz de CNPJ no escritório, com a matriz primeiro. Inclui a própria. */
    List<CompanyInfo> establishments(UUID companyId);

    default CompanyInfo require(UUID companyId) {
        return find(companyId).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMP_001, companyId));
    }
}
