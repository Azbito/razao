package dev.azbito.razao.plataforma.mensageria;

/**
 * Tópicos Kafka para onde os eventos de domínio são externalizados.
 * Consumidores externos (BI, notificações, integrações com ERP) leem daqui sem acoplar no banco.
 */
public final class Topicos {

    public static final String DOCUMENTO_FISCAL_REGISTRADO = "razao.fiscal.documento-registrado";
    public static final String APURACAO_FECHADA = "razao.apuracao.fechada";

    private Topicos() {
    }
}
