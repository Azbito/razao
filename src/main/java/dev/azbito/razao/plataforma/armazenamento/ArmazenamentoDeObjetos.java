package dev.azbito.razao.plataforma.armazenamento;

import java.net.URI;
import java.time.Instant;

/**
 * Armazenamento de arquivos (imagens). Em produção: Cloudflare R2. Local e testes: MinIO.
 * Os dois falam a API do S3, então a implementação é uma só ({@link ArmazenamentoS3}).
 */
public interface ArmazenamentoDeObjetos {

    void salvar(String chave, byte[] conteudo, String contentType);

    /** URL para o navegador baixar o objeto: assinada e temporária, ou pública se o bucket tiver domínio. */
    UrlDeLeitura urlDeLeitura(String chave);

    void remover(String chave);

    /** @param expiraEm nulo quando a URL é pública (domínio do R2) */
    record UrlDeLeitura(URI url, Instant expiraEm) {
    }
}
