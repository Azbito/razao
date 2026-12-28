package dev.azbito.razao.platform.storage;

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
class StorageConfig {

    private static final Logger log = LoggerFactory.getLogger(StorageConfig.class);

    /** Path-style (endpoint/bucket/chave): funciona igual no R2 e no MinIO. */
    private static final S3Configuration PATH_STYLE = S3Configuration.builder().pathStyleAccessEnabled(true).build();

    @Bean(destroyMethod = "close")
    S3Client s3Client(StorageProperties props) {
        return S3Client.builder()
            .endpointOverride(props.endpoint())
            .region(Region.of(props.region()))
            .credentialsProvider(credentials(props))
            .serviceConfiguration(PATH_STYLE)
            // O SDK v2 manda checksum CRC por padrão desde a 2.30; a Cloudflare recomenda
            // só quando obrigatório, para compatibilidade com o R2.
            .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
            .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
            .build();
    }

    @Bean(destroyMethod = "close")
    S3Presigner s3Presigner(StorageProperties props) {
        return S3Presigner.builder()
            .endpointOverride(props.signingEndpoint())
            .region(Region.of(props.region()))
            .credentialsProvider(credentials(props))
            .serviceConfiguration(PATH_STYLE)
            .build();
    }

    @Bean
    ObjectStorage objectStorage(S3Client s3, S3Presigner presigner, StorageProperties props) {
        return new S3ObjectStorage(s3, presigner, props);
    }

    @Bean
    @ConditionalOnProperty(name = "razao.storage.create-bucket", havingValue = "true")
    ApplicationRunner createBucket(S3Client s3, StorageProperties props) {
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

    private static StaticCredentialsProvider credentials(StorageProperties props) {
        return StaticCredentialsProvider.create(AwsBasicCredentials.create(props.accessKey(), props.secretKey()));
    }
}
