package dev.azbito.razao.platform.storage;

import java.net.URI;
import java.time.Instant;
import java.util.function.Supplier;

import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.UnavailableDependencyException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

/** Implementação S3: Cloudflare R2 em produção, MinIO local. */
class S3ObjectStorage implements ObjectStorage {

    private static final Logger log = LoggerFactory.getLogger(S3ObjectStorage.class);

    private final S3Client s3;
    private final S3Presigner presigner;
    private final StorageProperties props;

    S3ObjectStorage(S3Client s3, S3Presigner presigner, StorageProperties props) {
        this.s3 = s3;
        this.presigner = presigner;
        this.props = props;
    }

    @Override
    public void save(String key, byte[] content, String contentType) {
        run(() -> s3.putObject(PutObjectRequest.builder()
                .bucket(props.bucket())
                .key(key)
                .contentType(contentType)
                // Chave nunca é reaproveitada (tem UUID), então o objeto pode ficar em cache por muito tempo.
                .cacheControl("public, max-age=31536000, immutable")
                .build(),
            RequestBody.fromBytes(content)));
    }

    @Override
    public ReadUrl readUrl(String key) {
        if (!props.publicBaseUrl().isBlank()) {
            String base = props.publicBaseUrl().endsWith("/") ? props.publicBaseUrl() : props.publicBaseUrl() + "/";
            return new ReadUrl(URI.create(base + key), null);
        }
        var presigned = run(() -> presigner.presignGetObject(GetObjectPresignRequest.builder()
            .signatureDuration(props.urlValidity())
            .getObjectRequest(r -> r.bucket(props.bucket()).key(key))
            .build()));
        return new ReadUrl(URI.create(presigned.url().toString()), Instant.now().plus(props.urlValidity()));
    }

    @Override
    public void remove(String key) {
        run(() -> s3.deleteObject(r -> r.bucket(props.bucket()).key(key)));
    }

    private static <T> T run(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (SdkException e) {
            log.warn("Falha no armazenamento de objetos: {}", e.getMessage());
            throw new UnavailableDependencyException(ErrorCode.ARM_001, e);
        }
    }
}
