package dev.azbito.razao.platform.access;

/**
 * Partes do sistema em que uma função do escritório pode ler ou gravar. Os nomes são os mesmos do
 * {@code CHECK} de {@code office_role_permission} e das políticas de RLS.
 */
public enum Area {
    /** Cadastro e logo das empresas. */
    COMPANIES,
    /** Certificado A1 e credencial da Receita. */
    CREDENTIALS,
    /** Documentos fiscais e créditos. */
    DOCUMENTS,
    /** NF-e, NFS-e, perfis e serviços. */
    INVOICING,
    /** Lançamentos e balancete. */
    ACCOUNTING,
    /** Apuração, Simples Nacional e apuração assistida. */
    TAXES,
    /** Trilha de quem mudou o quê. */
    HISTORY
}
