package dev.azbito.razao.platform.storage;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param endpoint        R2: {@code https://<ACCOUNT_ID>.r2.cloudflarestorage.com}. Local: MinIO.
 * @param publicEndpoint host usado para assinar URLs quando o navegador não enxerga o endpoint interno
 *                        (ex.: compose, onde a API fala com {@code minio:9000} e o navegador com {@code localhost:9000}).
 *                        Vazio = mesmo que {@code endpoint}.
 * @param region          {@code auto} no R2; {@code us-east-1} no MinIO.
 * @param publicBaseUrl  domínio público ligado ao bucket no R2 (ex.: {@code https://imagens.exemplo.com.br}).
 *                        Preenchido, a API devolve URL direta (com CDN da Cloudflare) em vez de URL assinada.
 * @param createBucket     cria o bucket na subida se não existir. Só para dev/teste; em produção o Terraform cria.
 */
@ConfigurationProperties("razao.storage")
public record StorageProperties(
    @DefaultValue("http://localhost:9000") URI endpoint,
    @DefaultValue("") String publicEndpoint,
    @DefaultValue("razao-imagens") String bucket,
    @DefaultValue("us-east-1") String region,
    @DefaultValue("razao") String accessKey,
    @DefaultValue("razao-secret") String secretKey,
    @DefaultValue("") String publicBaseUrl,
    @DefaultValue("10m") Duration urlValidity,
    @DefaultValue("false") boolean createBucket) {

    URI signingEndpoint() {
        return publicEndpoint.isBlank() ? endpoint : URI.create(publicEndpoint);
    }
}
