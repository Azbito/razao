package dev.azbito.razao.invoicing.internal.nfe;

import java.time.OffsetDateTime;
import java.util.List;

import dev.azbito.razao.fiscal.AccessKey;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;

/**
 * Porta para os serviços da NF-e 4.00: autorização, consulta, eventos e situação do serviço.
 * {@link SoapSefaz} fala com a SEFAZ; {@link SimulatedSefaz} responde localmente.
 * <p>
 * Todos os métodos lançam {@link SefazUnavailableException} quando não há resposta. Nesse caso
 * <b>não se sabe</b> se o pedido foi recebido: quem chama consulta antes de mandar de novo.
 */
public interface SefazGateway {

    Reply authorize(Caller caller, String signedInvoice);

    Status query(Caller caller, AccessKey key);

    Reply sendEvent(Caller caller, String signedEvent);

    Reply serviceStatus(Caller caller);

    boolean simulated();

    /** Quem chama: o certificado identifica a empresa, a UF e o ambiente escolhem o servidor. */
    record Caller(String state, Environment environment, DigitalCertificate certificate) {
    }

    enum Outcome {
        /** Autorizada, evento registrado ou serviço em operação. */
        ACCEPTED,
        REJECTED,
        /** A SEFAZ já tinha recebido isto, ou ainda está processando: consulte a chave. */
        ASK_AGAIN
    }

    /**
     * @param protocol número do protocolo, só quando aceito
     * @param xml      {@code protNFe} ou {@code retEvento}, só quando aceito
     */
    record Reply(Outcome outcome, String code, String reason, String protocol, OffsetDateTime at, String xml) {

        static Reply refused(String code, String reason) {
            return new Reply(Outcome.REJECTED, code, reason, null, null, null);
        }

        static Reply askAgain(String code, String reason) {
            return new Reply(Outcome.ASK_AGAIN, code, reason, null, null, null);
        }
    }

    /**
     * Situação da nota pela chave.
     *
     * @param authorization nulo quando a SEFAZ não conhece a chave
     * @param events        eventos já registrados
     */
    record Status(String code, String reason, Reply authorization, List<RegisteredEvent> events) {
    }

    record RegisteredEvent(String type, int sequence, Reply reply) {
    }

    /** Sem resposta, serviço paralisado ou resposta ilegível. */
    final class SefazUnavailableException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        public SefazUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
