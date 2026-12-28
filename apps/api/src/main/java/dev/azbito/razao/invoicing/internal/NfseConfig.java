package dev.azbito.razao.invoicing.internal;

import java.net.URI;
import java.time.Clock;
import java.util.Map;

import dev.azbito.razao.invoicing.internal.nfe.DigitalCertificate;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.invoicing.internal.nfe.SchemaValidator;
import dev.azbito.razao.invoicing.internal.nfe.SefazTls;
import dev.azbito.razao.invoicing.internal.nfe.XmlSigner;
import dev.azbito.razao.invoicing.internal.nfse.DeclarationXml;
import dev.azbito.razao.invoicing.internal.nfse.HttpSefin;
import dev.azbito.razao.invoicing.internal.nfse.ServiceInvoiceGateway;
import dev.azbito.razao.invoicing.internal.nfse.SimulatedSefin;
import dev.azbito.razao.platform.secrets.SecretBox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class NfseConfig {

    private static final Logger log = LoggerFactory.getLogger(NfseConfig.class);

    @Bean
    DeclarationXml declarationXml(NfeProperties nfe) {
        return new DeclarationXml(nfe.applicationVersion());
    }

    @Bean
    ServiceInvoiceGateway serviceInvoiceGateway(NfseProperties props, NfeProperties nfe, SchemaValidator schema, XmlSigner signer,
                                                DigitalCertificate development, Clock clock, SecretBox secrets) {
        if (props.authorizer() == NfseProperties.Authorizer.SIMULATED) {
            log.warn("Sistema nacional da NFS-e simulado: nenhuma nota de serviço emitida aqui tem valor fiscal.");
            return new SimulatedSefin(schema, signer, development, clock, props.simulatedProduction());
        }
        secrets.requireRealKey("Emitir NFS-e no sistema nacional");
        return new HttpSefin(Map.of(Environment.PRODUCTION, folder(props.productionUrl()), Environment.TEST, folder(props.testUrl())),
            new SefazTls(NfeConfig.extraRoots(nfe)), props.connectTimeout(), props.readTimeout());
    }

    /** Sem a barra no fim, o último pedaço do endereço se perderia ao juntar o caminho. */
    private static URI folder(URI address) {
        return address.toString().endsWith("/") ? address : URI.create(address + "/");
    }
}
