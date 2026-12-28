package dev.azbito.razao.platform.messaging;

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
 * declarados como {@code KafkaTopic} do Strimzi e {@code razao.kafka.create-topics=false}.
 */
@Configuration(proxyBeanMethods = false)
@EnableAsync
@EnableScheduling
@EnableResilientMethods
class MessagingConfig {

    @Bean
    @ConditionalOnProperty(name = "razao.kafka.create-topics", havingValue = "true", matchIfMissing = true)
    NewTopic taxDocumentRegisteredTopic() {
        return TopicBuilder.name(Topics.TAX_DOCUMENT_REGISTERED).partitions(6).replicas(1).build();
    }

    @Bean
    @ConditionalOnProperty(name = "razao.kafka.create-topics", havingValue = "true", matchIfMissing = true)
    NewTopic documentCancelledTopic() {
        return TopicBuilder.name(Topics.DOCUMENT_CANCELLED).partitions(6).replicas(1).build();
    }

    @Bean
    @ConditionalOnProperty(name = "razao.kafka.create-topics", havingValue = "true", matchIfMissing = true)
    NewTopic taxPeriodReopenedTopic() {
        return TopicBuilder.name(Topics.TAX_PERIOD_REOPENED).partitions(3).replicas(1).build();
    }

    @Bean
    @ConditionalOnProperty(name = "razao.kafka.create-topics", havingValue = "true", matchIfMissing = true)
    NewTopic taxPeriodClosedTopic() {
        return TopicBuilder.name(Topics.TAX_PERIOD_CLOSED).partitions(3).replicas(1).build();
    }
}
