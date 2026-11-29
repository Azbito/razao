package dev.azbito.razao.plataforma.armazenamento;

import java.net.URI;
import java.time.Instant;
import java.util.function.Supplier;

import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.DependenciaIndisponivelException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

/** Implementação S3: Cloudflare R2 em produção, MinIO local. */
class ArmazenamentoS3 implements ArmazenamentoDeObjetos {

    private static final Logger log = LoggerFactory.getLogger(ArmazenamentoS3.class);

    private final S3Client s3;
    private final S3Presigner presigner;
    private final ArmazenamentoProperties props;

    ArmazenamentoS3(S3Client s3, S3Presigner presigner, ArmazenamentoProperties props) {
        this.s3 = s3;
        this.presigner = presigner;
        this.props = props;
    }

    @Override
    public void salvar(String chave, byte[] conteudo, String contentType) {
        executar(() -> s3.putObject(PutObjectRequest.builder()
                .bucket(props.bucket())
                .key(chave)
                .contentType(contentType)
                // Chave nunca é reaproveitada (tem UUID), então o objeto pode ficar em cache por muito tempo.
                .cacheControl("public, max-age=31536000, immutable")
                .build(),
            RequestBody.fromBytes(conteudo)));
    }

    @Override
    public UrlDeLeitura urlDeLeitura(String chave) {
        if (!props.urlPublicaBase().isBlank()) {
            String base = props.urlPublicaBase().endsWith("/") ? props.urlPublicaBase() : props.urlPublicaBase() + "/";
            return new UrlDeLeitura(URI.create(base + chave), null);
        }
        var assinada = executar(() -> presigner.presignGetObject(GetObjectPresignRequest.builder()
            .signatureDuration(props.validadeUrl())
            .getObjectRequest(r -> r.bucket(props.bucket()).key(chave))
            .build()));
        return new UrlDeLeitura(URI.create(assinada.url().toString()), Instant.now().plus(props.validadeUrl()));
    }

    @Override
    public void remover(String chave) {
        executar(() -> s3.deleteObject(r -> r.bucket(props.bucket()).key(chave)));
    }

    private static <T> T executar(Supplier<T> operacao) {
        try {
            return operacao.get();
        } catch (SdkException e) {
            log.warn("Falha no armazenamento de objetos: {}", e.getMessage());
            throw new DependenciaIndisponivelException(CodigoErro.ARM_001, e);
        }
    }
}
