package dev.azbito.razao.invoicing.internal;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.core.io.Resource;

/**
 * @param certificate          A1 autoassinado de desenvolvimento, usado só com a SEFAZ simulada
 * @param certificatePassword     senha dele
 * @param authorizer          {@code simulated} ou {@code sefaz}
 * @param applicationVersion     verProc no XML
 * @param simulatedProduction  a SEFAZ simulada aceita notas de produção, para demonstrar até a contabilidade
 * @param connectTimeout       conexão com a SEFAZ
 * @param readTimeout          espera pela resposta da SEFAZ
 * @param extraTrust           raízes de certificado a mais, para quando a ICP-Brasil trocar a dela
 * @param technicalContact     responsável pelo sistema emissor, exigido por alguns estados
 */
@ConfigurationProperties("razao.nfe")
public record NfeProperties(
    Resource certificate,
    String certificatePassword,
    @DefaultValue("simulated") Authorizer authorizer,
    String applicationVersion,
    @DefaultValue("false") boolean simulatedProduction,
    @DefaultValue("10s") Duration connectTimeout,
    @DefaultValue("60s") Duration readTimeout,
    @DefaultValue List<Resource> extraTrust,
    @DefaultValue TechnicalContact technicalContact) {

    public enum Authorizer { SIMULATED, SEFAZ }

    public record TechnicalContact(String taxId, String name, String email, String phone) {
    }
}
