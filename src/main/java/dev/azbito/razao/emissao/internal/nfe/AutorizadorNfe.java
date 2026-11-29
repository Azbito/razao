package dev.azbito.razao.emissao.internal.nfe;

import java.time.OffsetDateTime;

/**
 * Porta para o serviço NFeAutorizacao4 da SEFAZ (modo síncrono). Hoje há o adaptador
 * {@link SefazSimulada}; o adaptador real (SOAP com TLS mútuo usando o certificado A1) entra aqui
 * sem mudar o resto do módulo.
 */
public interface AutorizadorNfe {

    Retorno autorizar(String xmlAssinado);

    /**
     * @param xmlAutorizado {@code nfeProc} (NF-e + protocolo), só quando autorizada
     */
    record Retorno(boolean autorizada, String codigoStatus, String motivo, String protocolo,
                   OffsetDateTime recebidaEm, String xmlAutorizado) {

        public static Retorno rejeitada(String codigoStatus, String motivo, OffsetDateTime recebidaEm) {
            return new Retorno(false, codigoStatus, motivo, null, recebidaEm, null);
        }
    }
}
