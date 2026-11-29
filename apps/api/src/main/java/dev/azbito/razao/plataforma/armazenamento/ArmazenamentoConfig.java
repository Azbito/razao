package dev.azbito.razao.plataforma.armazenamento;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration(proxyBeanMethods = false)
class ArmazenamentoConfig {

    private static final Logger log = LoggerFactory.getLogger(ArmazenamentoConfig.class);

    /** Path-style (endpoint/bucket/chave): funciona igual no R2 e no MinIO. */
    private static final S3Configuration PATH_STYLE = S3Configuration.builder().pathStyleAccessEnabled(true).build();

    @Bean(destroyMethod = "close")
    S3Client s3Client(ArmazenamentoProperties props) {
        return S3Client.builder()
            .endpointOverride(props.endpoint())
            .region(Region.of(props.regiao()))
            .credentialsProvider(credenciais(props))
            .serviceConfiguration(PATH_STYLE)
            // O SDK v2 manda checksum CRC por padrão desde a 2.30; a Cloudflare recomenda
            // só quando obrigatório, para compatibilidade com o R2.
            .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
            .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
            .build();
    }

    @Bean(destroyMethod = "close")
    S3Presigner s3Presigner(ArmazenamentoProperties props) {
        return S3Presigner.builder()
            .endpointOverride(props.endpointParaAssinatura())
            .region(Region.of(props.regiao()))
            .credentialsProvider(credenciais(props))
            .serviceConfiguration(PATH_STYLE)
            .build();
    }

    @Bean
    ArmazenamentoDeObjetos armazenamentoDeObjetos(S3Client s3, S3Presigner presigner, ArmazenamentoProperties props) {
        return new ArmazenamentoS3(s3, presigner, props);
    }

    @Bean
    @ConditionalOnProperty(name = "razao.armazenamento.criar-bucket", havingValue = "true")
    ApplicationRunner criarBucket(S3Client s3, ArmazenamentoProperties props) {
        return args -> {
            try {
                s3.headBucket(r -> r.bucket(props.bucket()));
            } catch (S3Exception e) {
                if (e.statusCode() != 404) {
                    throw e;
                }
                log.info("Criando bucket {}", props.bucket());
                s3.createBucket(r -> r.bucket(props.bucket()));
            }
        };
    }

    private static StaticCredentialsProvider credenciais(ArmazenamentoProperties props) {
        return StaticCredentialsProvider.create(AwsBasicCredentials.create(props.accessKey(), props.secretKey()));
    }
}
