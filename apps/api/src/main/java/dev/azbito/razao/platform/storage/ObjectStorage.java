package dev.azbito.razao.platform.storage;

import java.net.URI;
import java.time.Instant;

/**
 * Armazenamento de arquivos (imagens). Em produção: Cloudflare R2. Local e testes: MinIO.
 * Os dois falam a API do S3, então a implementação é uma só ({@link S3ObjectStorage}).
 */
public interface ObjectStorage {

    void save(String key, byte[] content, String contentType);

    /** URL para o navegador baixar o objeto: assinada e temporária, ou pública se o bucket tiver domínio. */
    ReadUrl readUrl(String key);

    void remove(String key);

    /** @param expiresAt nulo quando a URL é pública (domínio do R2) */
    record ReadUrl(URI url, Instant expiresAt) {
    }
}
