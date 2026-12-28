package dev.azbito.razao.invoicing.internal.nfe;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Properties;

import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;

/** Endereço de cada serviço por estado e ambiente ({@code nfe/services.properties}). */
public final class SefazEndpoints {

    /** O nome do serviço entra no {@code namespace} do SOAP e na ação. */
    public enum Service {
        AUTHORIZATION("NFeAutorizacao4", "nfeAutorizacaoLote"),
        QUERY("NFeConsultaProtocolo4", "nfeConsultaNF"),
        EVENT("NFeRecepcaoEvento4", "nfeRecepcaoEvento"),
        STATUS("NFeStatusServico4", "nfeStatusServicoNF");

        final String wsdl;
        final String method;

        Service(String wsdl, String method) {
            this.wsdl = wsdl;
            this.method = method;
        }

        String namespace() {
            return "http://www.portalfiscal.inf.br/nfe/wsdl/" + wsdl;
        }
    }

    private final Properties services;

    public SefazEndpoints() {
        this(official());
    }

    SefazEndpoints(Properties services) {
        this.services = services;
    }

    private static Properties official() {
        var services = new Properties();
        try (var in = new InputStreamReader(Objects.requireNonNull(
                SefazEndpoints.class.getResourceAsStream("/nfe/services.properties")), StandardCharsets.UTF_8)) {
            services.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return services;
    }

    public URI of(String state, Environment environment, Service service) {
        String authorizer = require("STATE." + state);
        return URI.create(require(authorizer + "." + environment + "." + service));
    }

    private String require(String key) {
        String value = services.getProperty(key);
        if (value == null) {
            throw new IllegalArgumentException("Sem endereço da SEFAZ para " + key);
        }
        return value;
    }
}
