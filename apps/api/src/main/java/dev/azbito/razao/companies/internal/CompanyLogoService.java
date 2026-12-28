package dev.azbito.razao.companies.internal;

import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;
import dev.azbito.razao.platform.storage.ObjectStorage;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * Logo da empresa no bucket (Cloudflare R2 em produção).
 * <p>
 * O upload para o bucket acontece fora da transação do banco, como a chamada à calculadora.
 * Ordem: grava o objeto novo → troca a chave no banco → apaga o objeto antigo. Se o banco falhar,
 * o objeto novo é apagado (compensação). Se apagar o antigo falhar, sobra um órfão inofensivo,
 * que uma regra de ciclo de vida do bucket pode limpar.
 */
@Service
class CompanyLogoService {

    private static final Logger log = LoggerFactory.getLogger(CompanyLogoService.class);
    static final int MAX_SIZE = 2 * 1024 * 1024;

    private final CompanyRepository companies;
    private final ObjectStorage storage;
    private final TransactionTemplate transaction;

    CompanyLogoService(CompanyRepository companies, ObjectStorage storage, TransactionTemplate transaction) {
        this.companies = companies;
        this.storage = storage;
        this.transaction = transaction;
    }

    record LogoView(String url, @Nullable Instant expiresAt, @Nullable String contentType, @Nullable Integer sizeBytes) {
    }

    LogoView send(UUID companyId, MultipartFile file) {
        Company company = require(companyId);
        byte[] bytes = read(file);
        if (bytes.length == 0) {
            throw new BusinessRuleException(ErrorCode.EMP_005);
        }
        if (bytes.length > MAX_SIZE) {
            throw new BusinessRuleException(ErrorCode.EMP_006, MAX_SIZE / (1024 * 1024));
        }
        ImageType type = ImageType.detect(bytes)
            .orElseThrow(() -> new BusinessRuleException(ErrorCode.EMP_007));

        // Prefixo por escritório: mesmo com acesso ao bucket, os dados ficam separados por tenant.
        String key = "tenants/%s/companies/%s/logo-%s.%s"
            .formatted(company.tenantId(), companyId, UUID.randomUUID(), type.extension());
        storage.save(key, bytes, type.contentType());

        String previous;
        try {
            previous = transaction.execute(status -> require(companyId).replaceLogo(key));
        } catch (RuntimeException e) {
            removeQuietly(key);
            throw e;
        }
        if (previous != null) {
            removeQuietly(previous);
        }

        var url = storage.readUrl(key);
        return new LogoView(url.url().toString(), url.expiresAt(), type.contentType(), bytes.length);
    }

    LogoView find(UUID companyId) {
        String key = require(companyId).logoKey()
            .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMP_004, companyId));
        var url = storage.readUrl(key);
        return new LogoView(url.url().toString(), url.expiresAt(), null, null);
    }

    void remove(UUID companyId) {
        String previous = transaction.execute(status -> require(companyId).removeLogo());
        if (previous == null) {
            throw new ResourceNotFoundException(ErrorCode.EMP_004, companyId);
        }
        removeQuietly(previous);
    }

    private Company require(UUID companyId) {
        return companies.findById(companyId).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMP_001, companyId));
    }

    private static byte[] read(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new BusinessRuleException(ErrorCode.EMP_008);
        }
    }

    private void removeQuietly(String key) {
        try {
            storage.remove(key);
        } catch (RuntimeException e) {
            log.warn("Objeto órfão no bucket (será limpo pela regra de ciclo de vida): {}", key);
        }
    }
}
