package dev.azbito.razao.companies.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.companies.CityDirectory;
import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.companies.CompanyTaxId;
import dev.azbito.razao.companies.StateCode;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;
import dev.azbito.razao.platform.tenancy.TenantContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class CompanyService implements CompanyDirectory {

    private final CompanyRepository repository;
    /** Resolvido na hora do uso: o módulo que implementa a lista depende deste. */
    private final ObjectProvider<CityDirectory> cities;
    private final TransactionTemplate transaction;

    CompanyService(CompanyRepository repository, ObjectProvider<CityDirectory> cities, TransactionTemplate transaction) {
        this.repository = repository;
        this.cities = cities;
        this.transaction = transaction;
    }

    CompanyInfo create(String taxId, CompanyData data) {
        CompanyTaxId valid;
        try {
            valid = CompanyTaxId.of(taxId);
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException(ErrorCode.EMP_002, taxId).at("taxId");
        }
        requireCity(data);
        return transaction.execute(_ -> {
            if (repository.existsByTaxId(valid.value())) {
                throw new BusinessRuleException(ErrorCode.EMP_003, valid.formatted()).at("taxId");
            }
            repository.findByTaxIdStartingWithOrderByTaxIdAsc(valid.value().substring(0, 8)).stream()
                .filter(other -> other.regime() != data.regime())
                .findFirst()
                .ifPresent(other -> {
                    throw new BusinessRuleException(ErrorCode.EMP_011, other.data().legalName()).at("regime");
                });
            return repository.save(new Company(TenantContext.require(), valid, data)).data();
        });
    }

    CompanyInfo update(UUID id, CompanyData data) {
        requireCity(data);
        return transaction.execute(_ -> {
            var company = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMP_001, id));
            company.update(data);
            repository.findByTaxIdStartingWithOrderByTaxIdAsc(company.data().taxIdRoot())
                .forEach(e -> e.changeRegime(data.regime()));
            return company.data();
        });
    }

    /** Fora da transação: a consulta da lista é uma chamada HTTP. */
    private void requireCity(CompanyData data) {
        if (StateCode.of(data.state()).isEmpty()) {
            throw new BusinessRuleException(ErrorCode.EMP_010, data.state()).at("state");
        }
        boolean exists = StateCode.matches(data.state(), data.cityCode())
            && cities.getObject().exists(data.state(), data.cityCode()).orElse(true);
        if (!exists) {
            throw new BusinessRuleException(ErrorCode.EMP_009, String.valueOf(data.cityCode()), data.state()).at("cityCode");
        }
    }

    @Transactional(readOnly = true)
    List<CompanyInfo> list() {
        return repository.findAllByOrderByLegalNameAsc().stream().map(Company::data).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CompanyInfo> find(UUID companyId) {
        return repository.findById(companyId).map(Company::data);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CompanyInfo> establishments(UUID companyId) {
        return repository.findByTaxIdStartingWithOrderByTaxIdAsc(require(companyId).taxIdRoot()).stream().map(Company::data).toList();
    }
}
