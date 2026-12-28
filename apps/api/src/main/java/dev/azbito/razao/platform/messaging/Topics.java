package dev.azbito.razao.platform.messaging;

/**
 * Tópicos Kafka para onde os eventos de domínio são externalizados.
 * Consumidores externos (BI, notificações, integrações com ERP) leem daqui sem acoplar no banco.
 */
public final class Topics {

    public static final String TAX_DOCUMENT_REGISTERED = "razao.fiscal.document-registered";
    public static final String DOCUMENT_CANCELLED = "razao.fiscal.document-cancelled";
    public static final String TAX_PERIOD_CLOSED = "razao.tax-period.closed";
    public static final String TAX_PERIOD_REOPENED = "razao.tax-period.reopened";

    private Topics() {
    }
}
