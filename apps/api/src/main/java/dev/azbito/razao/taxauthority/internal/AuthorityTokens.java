package dev.azbito.razao.taxauthority.internal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import dev.azbito.razao.platform.secrets.SecretBox;
import dev.azbito.razao.taxauthority.internal.AuthorityGateway.Token;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Token de acesso, guardado até vencer. A Receita dá só dois por hora a cada credencial, então todas as
 * réplicas usam o mesmo, que fica cifrado no banco.
 */
@Component
class AuthorityTokens {

    /** Renova antes: o token não pode vencer no meio de um pedido. */
    private static final Duration MARGIN = Duration.ofMinutes(2);

    private final JdbcClient jdbc;
    private final AuthorityGateway authority;
    private final SecretBox secrets;
    private final Clock clock;

    AuthorityTokens(JdbcClient jdbc, AuthorityGateway authority, SecretBox secrets, Clock clock) {
        this.jdbc = jdbc;
        this.authority = authority;
        this.secrets = secrets;
        this.clock = clock;
    }

    private record Stored(byte @Nullable [] token, @Nullable Instant obtainedAt, @Nullable Instant expiresAt) {

        static Stored read(ResultSet rs, int row) throws SQLException {
            return new Stored(rs.getBytes("token"), instant(rs.getTimestamp("obtained_at")), instant(rs.getTimestamp("expires_at")));
        }

        private static @Nullable Instant instant(@Nullable Timestamp time) {
            return time == null ? null : time.toInstant();
        }
    }

    /**
     * A linha fica travada durante a renovação, com uma conexão do banco presa à espera da Receita. É de
     * propósito: dois pedidos ao mesmo tempo gastariam os dois tokens da hora. Acontece uma vez por hora.
     */
    @Transactional
    public String current(AuthorityCredential credential) {
        jdbc.sql("insert into authority_token (credential_id, tenant_id) values (:id, :tenant) on conflict do nothing")
            .param("id", credential.id()).param("tenant", credential.tenantId()).update();
        Stored stored = jdbc.sql("select token, obtained_at, expires_at from authority_token where credential_id = :id for update")
            .param("id", credential.id()).query(Stored::read).single();
        if (stored.token() != null && stored.expiresAt() != null && clock.instant().isBefore(stored.expiresAt().minus(MARGIN))) {
            return secrets.openText(stored.token(), context(credential.id()));
        }
        Token token = authority.authenticate(credential.clientId(),
            secrets.openText(credential.clientSecret(), secretContext(credential)));
        store(credential.id(), token);
        return token.value();
    }

    /** Guarda o token que provou que a credencial nova funciona: conta na cota da hora, então não se joga fora. */
    @Transactional
    public void keep(AuthorityCredential credential, Token token) {
        jdbc.sql("insert into authority_token (credential_id, tenant_id) values (:id, :tenant) on conflict do nothing")
            .param("id", credential.id()).param("tenant", credential.tenantId()).update();
        store(credential.id(), token);
    }

    /** @return falso se o token recusado acabou de ser obtido: pedir outro não adianta */
    @Transactional
    public boolean discard(AuthorityCredential credential) {
        return jdbc.sql("""
                update authority_token set token = null, expires_at = null
                 where credential_id = :id and obtained_at < :recent
                """)
            .param("id", credential.id())
            .param("recent", Timestamp.from(clock.instant().minus(MARGIN)))
            .update() > 0;
    }

    private void store(UUID credentialId, Token token) {
        Instant now = clock.instant();
        jdbc.sql("update authority_token set token = :token, obtained_at = :now, expires_at = :expires where credential_id = :id")
            .param("token", secrets.seal(token.value(), context(credentialId)))
            .param("now", Timestamp.from(now))
            .param("expires", Timestamp.from(now.plus(token.validity())))
            .param("id", credentialId).update();
    }

    private static String context(UUID credentialId) {
        return "authority-token:" + credentialId;
    }

    static String secretContext(AuthorityCredential credential) {
        return "authority-credential:%s:%s".formatted(credential.tenantId(), credential.taxIdRoot());
    }
}
