package dev.azbito.razao.fiscal.internal.calculadora;

import java.net.http.HttpClient;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

@Configuration(proxyBeanMethods = false)
class CalculadoraConfig {

    /**
     * Usa o {@link RestClient.Builder} do Spring Boot, que já vem com os conversores Jackson e a
     * instrumentação do Micrometer: cada chamada à calculadora vira métrica e span no trace.
     */
    @Bean
    CalculadoraTributosApi calculadoraTributosApi(RestClient.Builder builder, CalculadoraProperties props) {
        var httpClient = HttpClient.newBuilder()
            .connectTimeout(props.connectTimeout())
            .version(HttpClient.Version.HTTP_1_1)
            .build();
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(props.readTimeout());

        RestClient restClient = builder
            .baseUrl(props.baseUrl().toString())
            .requestFactory(requestFactory)
            .build();

        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient))
            .build()
            .createClient(CalculadoraTributosApi.class);
    }
}
