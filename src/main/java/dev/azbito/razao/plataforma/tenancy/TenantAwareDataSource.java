package dev.azbito.razao.plataforma.tenancy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DelegatingDataSource;

/**
 * Antes de entregar uma conexão, grava o escritório atual em {@code app.escritorio_id}.
 * As políticas de Row Level Security do PostgreSQL leem esse valor e filtram todas as tabelas
 * multi-tenant. Sem escritório ligado, o valor fica vazio e as políticas não retornam nenhuma
 * linha (fail closed): um bug no código não vaza dados de outro escritório.
 * <p>
 * A conexão é obtida no início da transação, então o tenant precisa estar ligado antes dela
 * começar. Por isso os listeners de eventos ligam o tenant e só depois chamam o serviço
 * transacional.
 */
public class TenantAwareDataSource extends DelegatingDataSource {

    private static final String SQL = "select set_config('app.escritorio_id', ?, false)";

    public TenantAwareDataSource(DataSource alvo) {
        super(alvo);
    }

    @Override
    public Connection getConnection() throws SQLException {
        return aplicarTenant(super.getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return aplicarTenant(super.getConnection(username, password));
    }

    private static Connection aplicarTenant(Connection conexao) throws SQLException {
        String escritorio = TenantContext.atual().map(UUID::toString).orElse("");
        try (PreparedStatement ps = conexao.prepareStatement(SQL)) {
            ps.setString(1, escritorio);
            ps.execute();
        } catch (SQLException e) {
            conexao.close();
            throw e;
        }
        return conexao;
    }
}
