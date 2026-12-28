package dev.azbito.razao.platform.access;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.platform.tenancy.TenantContext;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class AccessStore {

    private final JdbcClient jdbc;

    AccessStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private record Membership(String role, boolean administrator, boolean allCompanies, Map<Area, Level> permissions) {
    }

    /** Quem entra pela primeira vez é registrado sem função, para aparecer na tela do administrador. */
    @Transactional
    Access current() {
        var actor = TenantContext.actor();
        var membership = find(actor.id());
        if (membership.isEmpty() && !actor.id().isEmpty()) {
            jdbc.sql("""
                    insert into office_member (id, tenant_id, user_id, name, email)
                    values (:id, :tenant, :user, :name, :email)
                    on conflict (tenant_id, user_id) do nothing
                    """)
                .param("id", UUID.randomUUID())
                .param("tenant", TenantContext.require())
                .param("user", actor.id())
                .param("name", actor.name())
                .param("email", actor.email())
                .update();
        }
        var found = membership.orElse(new Membership(null, false, false, Map.of()));
        boolean administrator = actor.officeAdmin() || found.administrator();
        return new Access(found.role(), administrator, administrator || found.allCompanies(), found.permissions());
    }

    private Optional<Membership> find(String userId) {
        return jdbc.sql("""
                select r.name, coalesce(r.administrator, false) as administrator, m.all_companies, p.area, p.level
                  from office_member m
                  left join office_role r on r.id = m.role_id
                  left join office_role_permission p on p.role_id = r.id
                 where m.tenant_id = app_tenant() and m.user_id = :user
                """)
            .param("user", userId)
            .query(rs -> {
                String role = null;
                boolean administrator = false;
                boolean allCompanies = false;
                var permissions = new EnumMap<Area, Level>(Area.class);
                boolean found = false;
                while (rs.next()) {
                    found = true;
                    role = rs.getString("name");
                    administrator = rs.getBoolean("administrator");
                    allCompanies = role != null && rs.getBoolean("all_companies");
                    String area = rs.getString("area");
                    if (area != null) {
                        permissions.put(Area.valueOf(area), Level.valueOf(rs.getString("level")));
                    }
                }
                return found ? Optional.of(new Membership(role, administrator, allCompanies, permissions)) : Optional.<Membership>empty();
            });
    }

    /** O RLS esconde a empresa de quem não tem acesso a ela: para a pessoa, ela não existe. */
    @Transactional(readOnly = true)
    boolean sees(UUID companyId) {
        return jdbc.sql("select exists(select 1 from company where id = :id)")
            .param("id", companyId).query(Boolean.class).single();
    }
}
