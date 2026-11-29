package dev.azbito.razao.plataforma.mensageria;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Habilita listeners assíncronos, {@code @Retryable}/{@code @ConcurrencyLimit} nativos do
 * Spring Framework 7 e cria os tópicos em ambiente local. No Kubernetes os tópicos são
 * declarados como {@code KafkaTopic} do Strimzi e {@code razao.kafka.criar-topicos=false}.
 */
@Configuration(proxyBeanMethods = false)
@EnableAsync
@EnableScheduling
@EnableResilientMethods
class MensageriaConfig {

    @Bean
    @ConditionalOnProperty(name = "razao.kafka.criar-topicos", havingValue = "true", matchIfMissing = true)
    NewTopic topicoDocumentoRegistrado() {
        return TopicBuilder.name(Topicos.DOCUMENTO_FISCAL_REGISTRADO).partitions(6).replicas(1).build();
    }

    @Bean
    @ConditionalOnProperty(name = "razao.kafka.criar-topicos", havingValue = "true", matchIfMissing = true)
    NewTopic topicoApuracaoFechada() {
        return TopicBuilder.name(Topicos.APURACAO_FECHADA).partitions(3).replicas(1).build();
    }
}
