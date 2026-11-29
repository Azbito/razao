package dev.azbito.razao.plataforma.armazenamento;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param endpoint        R2: {@code https://<ACCOUNT_ID>.r2.cloudflarestorage.com}. Local: MinIO.
 * @param endpointPublico host usado para assinar URLs quando o navegador não enxerga o endpoint interno
 *                        (ex.: compose, onde a API fala com {@code minio:9000} e o navegador com {@code localhost:9000}).
 *                        Vazio = mesmo que {@code endpoint}.
 * @param regiao          {@code auto} no R2; {@code us-east-1} no MinIO.
 * @param urlPublicaBase  domínio público ligado ao bucket no R2 (ex.: {@code https://imagens.exemplo.com.br}).
 *                        Preenchido, a API devolve URL direta (com CDN da Cloudflare) em vez de URL assinada.
 * @param criarBucket     cria o bucket na subida se não existir. Só para dev/teste; em produção o Terraform cria.
 */
@ConfigurationProperties("razao.armazenamento")
public record ArmazenamentoProperties(
    @DefaultValue("http://localhost:9000") URI endpoint,
    @DefaultValue("") String endpointPublico,
    @DefaultValue("razao-imagens") String bucket,
    @DefaultValue("us-east-1") String regiao,
    @DefaultValue("razao") String accessKey,
    @DefaultValue("razao-secret") String secretKey,
    @DefaultValue("") String urlPublicaBase,
    @DefaultValue("10m") Duration validadeUrl,
    @DefaultValue("false") boolean criarBucket) {

    URI endpointParaAssinatura() {
        return endpointPublico.isBlank() ? endpoint : URI.create(endpointPublico);
    }
}
