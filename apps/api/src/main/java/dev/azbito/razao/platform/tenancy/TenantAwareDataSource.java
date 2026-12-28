package dev.azbito.razao.platform.tenancy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DelegatingDataSource;

/**
 * Antes de entregar uma conexão, grava o escritório atual em {@code app.tenant_id} e quem está
 * usando em {@code app.user_id}/{@code app.user_name}, que a trilha de auditoria do banco copia e as
 * políticas de permissão por usuário consultam.
 * As políticas de Row Level Security do PostgreSQL leem esse valor e filtram todas as tabelas
 * multi-tenant. Sem escritório ligado, o valor fica vazio e as políticas não retornam nenhuma
 * linha (fail closed): um bug no código não vaza dados de outro escritório.
 * <p>
 * A conexão é obtida no início da transação, então o tenant precisa estar ligado antes dela
 * começar. Por isso os listeners de eventos ligam o tenant e só depois chamam o serviço
 * transacional.
 */
public class TenantAwareDataSource extends DelegatingDataSource {

    private static final String SQL = """
        select set_config('app.tenant_id', ?, false), set_config('app.user_id', ?, false),
               set_config('app.user_name', ?, false), set_config('app.system', ?, false),
               set_config('app.office_admin', ?, false)""";

    public TenantAwareDataSource(DataSource target) {
        super(target);
    }

    @Override
    public Connection getConnection() throws SQLException {
        return applyTenant(super.getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return applyTenant(super.getConnection(username, password));
    }

    private static Connection applyTenant(Connection connection) throws SQLException {
        String tenant = TenantContext.current().map(UUID::toString).orElse("");
        try (PreparedStatement ps = connection.prepareStatement(SQL)) {
            var actor = TenantContext.actor();
            ps.setString(1, tenant);
            ps.setString(2, actor.id());
            ps.setString(3, actor.name());
            ps.setString(4, actor.system() ? "on" : "");
            ps.setString(5, actor.officeAdmin() ? "on" : "");
            ps.execute();
        } catch (SQLException e) {
            connection.close();
            throw e;
        }
        return connection;
    }
}
