package dev.azbito.razao.accounting.internal;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

interface AccountRepository extends JpaRepository<Account, String> {

    List<Account> findAllByOrderByCodeAsc();

    List<Account> findByCodeIn(Collection<String> codes);
}
