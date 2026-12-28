package dev.azbito.razao.invoicing.internal.nfse;

import java.util.Optional;

import dev.azbito.razao.invoicing.internal.nfe.DigitalCertificate;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;

/**
 * Porta para o emissor nacional da NFS-e (SEFIN Nacional). {@link HttpSefin} fala com ele;
 * {@link SimulatedSefin} responde localmente.
 * <p>
 * Todos os métodos lançam {@link SefinUnavailableException} quando não há resposta. Nesse caso
 * <b>não se sabe</b> se o pedido foi recebido: quem chama procura pela declaração antes de mandar de novo.
 */
public interface ServiceInvoiceGateway {

    Reply issue(Caller caller, String signedDeclaration);

    /** A NFS-e gerada a partir da declaração; vazio se o sistema nacional não a tem. */
    Optional<String> find(Caller caller, String declarationId);

    Reply cancel(Caller caller, String accessKey, String signedRequest);

    /** O evento de cancelamento já registrado para a nota. */
    Optional<String> findCancellation(Caller caller, String accessKey);

    boolean simulated();

    /**
     * O certificado identifica a empresa; o ambiente escolhe o endereço.
     *
     * @param legalName só o simulador usa: o sistema nacional busca o nome no cadastro do CNPJ
     */
    record Caller(Environment environment, DigitalCertificate certificate, String legalName) {
    }

    sealed interface Reply {

        /** @param xml a {@code NFSe} ou o {@code evento}, assinados pelo sistema nacional */
        record Accepted(String xml) implements Reply {
        }

        record Refused(String code, String reason) implements Reply {
        }

        /** O sistema nacional diz que já tinha recebido isto: procure pelo que ele tem. */
        record AlreadyReceived(String code, String reason) implements Reply {
        }
    }

    /** Sem resposta, serviço fora do ar ou resposta que não dá para ler. */
    final class SefinUnavailableException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        public SefinUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
