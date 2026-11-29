package dev.azbito.razao.emissao.internal;

import java.io.IOException;
import java.time.Clock;

import dev.azbito.razao.emissao.internal.nfe.AssinadorXml;
import dev.azbito.razao.emissao.internal.nfe.AutorizadorNfe;
import dev.azbito.razao.emissao.internal.nfe.CertificadoDigital;
import dev.azbito.razao.emissao.internal.nfe.MontadorXmlNfe;
import dev.azbito.razao.emissao.internal.nfe.SefazSimulada;
import dev.azbito.razao.emissao.internal.nfe.ValidadorSchema;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** As classes de NF-e são Java puro (testáveis sem Spring); aqui elas viram beans. */
@Configuration(proxyBeanMethods = false)
class NfeConfig {

    private static final Logger log = LoggerFactory.getLogger(NfeConfig.class);

    @Bean
    @ConditionalOnMissingBean
    Clock relogio() {
        return Clock.systemUTC();
    }

    @Bean
    CertificadoDigital certificadoDigital(NfeProperties props) throws IOException {
        var certificado = CertificadoDigital.carregar(props.certificado().getInputStream(),
            props.senhaCertificado().toCharArray());
        var titular = certificado.certificado().getSubjectX500Principal().getName();
        if (titular.contains("SEM VALOR FISCAL")) {
            log.warn("NF-e assinada com o certificado de desenvolvimento ({}). Não use em produção.", titular);
        }
        return certificado;
    }

    @Bean
    AssinadorXml assinadorXml(CertificadoDigital certificado) {
        return new AssinadorXml(certificado);
    }

    @Bean
    MontadorXmlNfe montadorXmlNfe(NfeProperties props) {
        return new MontadorXmlNfe(props.versaoAplicativo());
    }

    @Bean
    ValidadorSchema validadorSchemaNfe() {
        return new ValidadorSchema();
    }

    @Bean
    @ConditionalOnProperty(name = "razao.nfe.autorizador", havingValue = "simulado", matchIfMissing = true)
    AutorizadorNfe sefazSimulada(ValidadorSchema schema, Clock relogio) {
        log.info("Autorizador de NF-e: SEFAZ simulada (homologação local)");
        return new SefazSimulada(schema, relogio);
    }
}
