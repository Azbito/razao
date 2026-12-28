package dev.azbito.razao.invoicing.internal;

import java.io.IOException;
import java.io.InputStream;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.util.ArrayList;

import dev.azbito.razao.companies.TaxId;
import dev.azbito.razao.invoicing.internal.nfe.DigitalCertificate;
import dev.azbito.razao.invoicing.internal.nfe.InvoiceXmlBuilder;
import dev.azbito.razao.invoicing.internal.nfe.SchemaValidator;
import dev.azbito.razao.invoicing.internal.nfe.SefazEndpoints;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway;
import dev.azbito.razao.invoicing.internal.nfe.SefazTls;
import dev.azbito.razao.invoicing.internal.nfe.SimulatedSefaz;
import dev.azbito.razao.invoicing.internal.nfe.SoapSefaz;
import dev.azbito.razao.invoicing.internal.nfe.XmlSigner;
import dev.azbito.razao.platform.secrets.SecretBox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** As classes de NF-e são Java puro (testáveis sem Spring); aqui elas viram beans. */
@Configuration(proxyBeanMethods = false)
class NfeConfig {

    private static final Logger log = LoggerFactory.getLogger(NfeConfig.class);

    /** Só a SEFAZ simulada usa este. A de verdade exige o certificado de cada empresa. */
    @Bean
    DigitalCertificate developmentCertificate(NfeProperties props) throws IOException {
        return DigitalCertificate.load(props.certificate().getContentAsByteArray(), props.certificatePassword().toCharArray());
    }

    @Bean
    XmlSigner xmlSigner() {
        return new XmlSigner();
    }

    @Bean
    InvoiceXmlBuilder invoiceXmlBuilder(NfeProperties props) {
        var contact = props.technicalContact();
        if (contact.taxId() == null || contact.taxId().isBlank()) {
            return new InvoiceXmlBuilder(props.applicationVersion(), null);
        }
        if (!TaxId.validCompanyTaxId(contact.taxId())) {
            throw new IllegalStateException("razao.nfe.technical-contact.tax-id não é um CNPJ válido (só números)");
        }
        return new InvoiceXmlBuilder(props.applicationVersion(),
            new InvoiceXmlBuilder.TechnicalContact(contact.taxId(), contact.name(), contact.email(), contact.phone()));
    }

    @Bean
    SchemaValidator invoiceSchemaValidator() {
        return new SchemaValidator();
    }

    @Bean
    SefazGateway sefazGateway(NfeProperties props, SchemaValidator schema, Clock clock, SecretBox secrets) {
        if (props.authorizer() == NfeProperties.Authorizer.SIMULATED) {
            log.warn("SEFAZ simulada: nenhuma nota emitida aqui tem valor fiscal.");
            return new SimulatedSefaz(schema, clock, props.simulatedProduction());
        }
        secrets.requireRealKey("Emitir na SEFAZ");
        return new SoapSefaz(new SefazEndpoints(), new SefazTls(extraRoots(props)), props.connectTimeout(), props.readTimeout());
    }

    static ArrayList<X509Certificate> extraRoots(NfeProperties props) {
        var roots = new ArrayList<X509Certificate>();
        for (var resource : props.extraTrust()) {
            try (InputStream in = resource.getInputStream()) {
                CertificateFactory.getInstance("X.509").generateCertificates(in).forEach(c -> roots.add((X509Certificate) c));
            } catch (IOException | CertificateException e) {
                throw new IllegalStateException("Certificado de razao.nfe.extra-trust ilegível: " + resource, e);
            }
        }
        return roots;
    }
}
