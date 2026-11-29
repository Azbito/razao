package dev.azbito.razao.emissao.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

/**
 * @param certificado        A1 em PKCS#12. O padrão é um autoassinado de desenvolvimento, sem valor fiscal.
 * @param senhaCertificado   senha do PKCS#12
 * @param autorizador        só {@code simulado} por enquanto (ver ADR 0006)
 * @param versaoAplicativo   verProc no XML
 */
@ConfigurationProperties("razao.nfe")
public record NfeProperties(Resource certificado, String senhaCertificado, String autorizador, String versaoAplicativo) {
}
