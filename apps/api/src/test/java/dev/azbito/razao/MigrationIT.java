package dev.azbito.razao;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Atualiza um banco que já tem dados, com um dono sem superpoderes, como em produção: o superusuário
 * dos outros testes ignora o Row Level Security e esconderia uma migração que não enxerga as linhas.
 */
class MigrationIT {

    private static final String TENANT = "10000000-0000-0000-0000-000000000001";

    @Test
    void oldDatabaseWithDataUpgrades() throws SQLException {
        try (var postgres = new PostgreSQLContainer("postgres:17-alpine").withInitScript("db/init-roles.sql")) {
            postgres.start();
            try (var admin = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                 var sql = admin.createStatement()) {
                sql.execute("create role schema_owner login password 'owner'");
                sql.execute("create database upgrade owner schema_owner");
            }
            String url = postgres.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/upgrade$1");
            migrate(url, MigrationVersion.fromVersion("5"));
            try (var admin = DriverManager.getConnection(url, postgres.getUsername(), postgres.getPassword())) {
                fill(admin);
                migrate(url, MigrationVersion.LATEST);
                check(admin);
            }
        }
    }

    private static void migrate(String url, MigrationVersion target) {
        Flyway.configure().dataSource(url, "schema_owner", "owner").locations("classpath:db/migration").target(target).load().migrate();
    }

    private static void fill(Connection db) throws SQLException {
        try (var sql = db.createStatement()) {
            sql.execute("""
                insert into empresa (id, escritorio_id, cnpj, razao_social, uf, municipio_ibge, regime, criado_em) values
                  ('20000000-0000-0000-0000-000000000001', '%1$s', '11222333000181', 'Regular', 'SP', 3554003, 'REGULAR', now()),
                  ('20000000-0000-0000-0000-000000000002', '%1$s', '11444777000161', 'Simples', 'SP', 3554003, 'SIMPLES_NACIONAL', now());
                insert into documento_fiscal (id, escritorio_id, empresa_id, tipo, modelo, numero, emitido_em, competencia,
                    valor_operacao, cbs, ibs_uf, ibs_mun, imposto_seletivo, calculo_simulado, criado_em) values
                  ('30000000-0000-0000-0000-000000000001', '%1$s', '20000000-0000-0000-0000-000000000001', 'SAIDA', '55', '1',
                   '2026-12-31T22:00:00-03:00', '2026-12-01', 1000, 9, 1, 0, 0, false, now()),
                  ('30000000-0000-0000-0000-000000000002', '%1$s', '20000000-0000-0000-0000-000000000002', 'SAIDA', '55', '1',
                   '2026-12-10T10:00:00-03:00', '2026-12-01', 500, 0, 0, 0, 0, false, now());
                insert into item_documento (id, escritorio_id, documento_id, numero, descricao, ncm, cst, c_class_trib, quantidade, unidade,
                    valor, base_calculo, aliquota_cbs, cbs, aliquota_ibs_uf, ibs_uf, aliquota_ibs_mun, ibs_mun, imposto_seletivo)
                select gen_random_uuid(), escritorio_id, id, 1, 'Arroz', '10063021', '000', '000001', 1, 'UN', valor_operacao,
                       valor_operacao, 0.9, cbs, 0.1, ibs_uf, 0, 0, 0 from documento_fiscal;
                insert into nota_fiscal (id, escritorio_id, empresa_id, documento_fiscal_id, perfil_id, serie, numero, chave_acesso, emitida_em,
                    competencia, ambiente, status, destinatario_documento, destinatario_nome, valor_total, cbs, ibs, protocolo, autorizada_em, xml)
                values ('40000000-0000-0000-0000-000000000001', '%1$s', '20000000-0000-0000-0000-000000000001',
                    '30000000-0000-0000-0000-000000000001', gen_random_uuid(), 1, 1, '35261211222333000181550010000000011123456780',
                    now(), '2026-12-01', 'PRODUCAO', 'AUTORIZADA', '11444777000161', 'Cliente', 1000, 9, 1, '135260000000001', now(), '<nfeProc/>');
                insert into apuracao (id, escritorio_id, empresa_id, competencia, debito_cbs, qtd_documentos, status, fechada_em) values
                  (gen_random_uuid(), '%1$s', '20000000-0000-0000-0000-000000000001', '2026-11-01', 9, 1, 'FECHADA', now()),
                  (gen_random_uuid(), '%1$s', '20000000-0000-0000-0000-000000000001', '2026-12-01', 9, 1, 'ABERTA', null);
                """.formatted(TENANT));
        }
    }

    private static void check(Connection db) throws SQLException {
        assertThat(value(db, "select status from invoice")).isEqualTo("AUTHORIZED");
        assertThat(value(db, "select string_agg(e.regime || '=' || coalesce(i.activity_code, '-'), ',' order by e.regime) from tax_document_item i"
            + " join tax_document d on d.id = i.document_id join company e on e.id = d.company_id"))
            .isEqualTo("REGULAR=-,SIMPLIFIED=01");
        assertThat(value(db, "select string_agg(posted_on::text, ',' order by posted_on) from tax_document"))
            .as("31/12 às 22h continua no dia 31").isEqualTo("2026-12-10,2026-12-31");
        assertThat(value(db, "select count(*) || ' ' || min(tax_id_root) || ' ' || sum(debit_cbs) from tax_period_closing"))
            .isEqualTo("1 11222333 9.00");
        assertThat(value(db, "select string_agg(relname, ',') from pg_class c join pg_attribute a on a.attrelid = c.oid"
            + " where c.relkind = 'r' and a.attname = 'tenant_id' "
            // A fila de eventos é lida pelo dono ao migrar: a trava vale para a aplicação, sem o FORCE.
            + " and not (relrowsecurity and (relforcerowsecurity or relname = 'event_publication'))"))
            .as("tabelas que ficaram sem a trava por escritório").isNull();
    }

    private static String value(Connection db, String sql) throws SQLException {
        try (var statement = db.createStatement(); var row = statement.executeQuery(sql)) {
            row.next();
            return row.getString(1);
        }
    }
}
