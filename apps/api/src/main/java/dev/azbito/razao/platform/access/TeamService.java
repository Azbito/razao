package dev.azbito.razao.platform.access;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import dev.azbito.razao.platform.errors.ApplicationException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;
import dev.azbito.razao.platform.tenancy.TenantContext;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cadastro da equipe. Só o administrador chega aqui; o RLS também recusa a escrita de qualquer outro. */
@Service
class TeamService {

    private static final Map<Area, Level> READ_ALL = levels(Level.READ, Area.values());

    /** Ponto de partida de um escritório novo. O administrador muda, apaga ou cria outras. */
    private static final List<RoleData> DEFAULTS = List.of(
        new RoleData("Administrador", true, Map.of()),
        new RoleData("Contador", false, with(levels(Level.WRITE, Area.values()), Map.of(Area.HISTORY, Level.READ))),
        new RoleData("Auxiliar", false, with(READ_ALL, levels(Level.WRITE, Area.DOCUMENTS, Area.INVOICING, Area.ACCOUNTING))),
        new RoleData("Atendente", false, Map.of(Area.COMPANIES, Level.READ, Area.DOCUMENTS, Level.READ, Area.INVOICING, Level.WRITE)),
        new RoleData("Auditor", false, READ_ALL));

    private final JdbcClient jdbc;

    TeamService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record RoleData(String name, boolean administrator, Map<Area, Level> permissions) {
    }

    record Role(UUID id, String name, boolean administrator, Map<Area, Level> permissions, int members) {
    }

    /** @param self é quem está pedindo: o próprio acesso não se altera */
    record Member(UUID id, String name, String email, UUID roleId, boolean allCompanies, List<String> taxIdRoots, boolean self) {
    }

    record MemberAccess(UUID roleId, boolean allCompanies, Set<String> taxIdRoots) {
    }

    private static Map<Area, Level> levels(Level level, Area... areas) {
        var map = new EnumMap<Area, Level>(Area.class);
        for (Area area : areas) {
            map.put(area, level);
        }
        return map;
    }

    private static Map<Area, Level> with(Map<Area, Level> base, Map<Area, Level> changes) {
        var map = new EnumMap<Area, Level>(base);
        map.putAll(changes);
        return map;
    }

    // ------------------------------------------------------------------ funções

    @Transactional
    List<Role> roles() {
        seedDefaults();
        var permissions = new java.util.HashMap<UUID, Map<Area, Level>>();
        jdbc.sql("select role_id, area, level from office_role_permission where tenant_id = app_tenant()")
            .query(rs -> {
                permissions.computeIfAbsent(rs.getObject("role_id", UUID.class), _ -> new EnumMap<>(Area.class))
                    .put(Area.valueOf(rs.getString("area")), Level.valueOf(rs.getString("level")));
            });
        return jdbc.sql("""
                select r.id, r.name, r.administrator, count(m.id) as members
                  from office_role r left join office_member m on m.role_id = r.id
                 where r.tenant_id = app_tenant()
                 group by r.id
                 order by r.administrator desc, lower(r.name)
                """)
            .query((rs, _) -> {
                var id = rs.getObject("id", UUID.class);
                return new Role(id, rs.getString("name"), rs.getBoolean("administrator"),
                    permissions.getOrDefault(id, Map.of()), rs.getInt("members"));
            })
            .list();
    }

    @Transactional
    UUID create(RoleData data) {
        seedDefaults();
        var id = UUID.randomUUID();
        requireFreeName(data.name(), id);
        insert(id, data);
        return id;
    }

    @Transactional
    void update(UUID id, RoleData data) {
        requireNotOwnRole(id);
        requireFreeName(data.name(), id);
        int changed = jdbc.sql("""
                update office_role set name = :name, administrator = :administrator
                 where id = :id and tenant_id = app_tenant()
                """)
            .param("name", data.name().strip()).param("administrator", data.administrator()).param("id", id)
            .update();
        if (changed == 0) {
            throw new ResourceNotFoundException(ErrorCode.EQP_002, id);
        }
        jdbc.sql("delete from office_role_permission where role_id = :id").param("id", id).update();
        grant(id, data.permissions());
    }

    @Transactional
    void delete(UUID id) {
        requireNotOwnRole(id);
        if (jdbc.sql("select exists(select 1 from office_member where role_id = :id)").param("id", id).query(Boolean.class).single()) {
            throw new ApplicationException(ErrorCode.EQP_004);
        }
        if (jdbc.sql("delete from office_role where id = :id and tenant_id = app_tenant()").param("id", id).update() == 0) {
            throw new ResourceNotFoundException(ErrorCode.EQP_002, id);
        }
    }

    /** Escritório sem função nenhuma recebe as de fábrica. */
    private void seedDefaults() {
        if (!jdbc.sql("select exists(select 1 from office_role where tenant_id = app_tenant())").query(Boolean.class).single()) {
            DEFAULTS.forEach(role -> insert(UUID.randomUUID(), role));
        }
    }

    private void insert(UUID id, RoleData data) {
        jdbc.sql("insert into office_role (id, tenant_id, name, administrator) values (:id, :tenant, :name, :administrator)")
            .param("id", id).param("tenant", TenantContext.require())
            .param("name", data.name().strip()).param("administrator", data.administrator())
            .update();
        grant(id, data.permissions());
    }

    private void grant(UUID roleId, Map<Area, Level> permissions) {
        if (permissions.isEmpty()) {
            return;
        }
        jdbc.sql("""
                insert into office_role_permission (role_id, tenant_id, area, level)
                select :role, app_tenant(), p.area, p.level
                  from unnest(cast(:areas as text[]), cast(:levels as text[])) as p(area, level)
                """)
            .param("role", roleId)
            .param("areas", permissions.keySet().stream().map(Enum::name).toArray(String[]::new))
            .param("levels", permissions.values().stream().map(Enum::name).toArray(String[]::new))
            .update();
    }

    private void requireFreeName(String name, UUID id) {
        if (jdbc.sql("select exists(select 1 from office_role where tenant_id = app_tenant() and lower(name) = lower(:name) and id <> :id)")
            .param("name", name.strip()).param("id", id).query(Boolean.class).single()) {
            throw new ApplicationException(ErrorCode.EQP_003, name.strip()).at("name");
        }
    }

    /** Quem tira o próprio acesso não consegue devolvê-lo: outra pessoa precisa fazer. */
    private void requireNotOwnRole(UUID roleId) {
        if (jdbc.sql("select exists(select 1 from office_member where tenant_id = app_tenant() and user_id = :user and role_id = :role)")
            .param("user", TenantContext.actor().id()).param("role", roleId).query(Boolean.class).single()) {
            throw new ApplicationException(ErrorCode.EQP_005);
        }
    }

    // ------------------------------------------------------------------ pessoas

    @Transactional(readOnly = true)
    List<Member> members() {
        String self = TenantContext.actor().id();
        return jdbc.sql("""
                select m.id, m.user_id, m.name, m.email, m.role_id, m.all_companies,
                       array_remove(array_agg(c.tax_id_root order by c.tax_id_root), null) as roots
                  from office_member m left join office_member_company c on c.member_id = m.id
                 where m.tenant_id = app_tenant()
                 group by m.id
                 order by m.role_id is not null, lower(m.name)
                """)
            .query((rs, _) -> new Member(rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("email"),
                rs.getObject("role_id", UUID.class), rs.getBoolean("all_companies"), strings(rs, "roots"),
                self.equals(rs.getString("user_id"))))
            .list();
    }

    private static List<String> strings(ResultSet rs, String column) throws SQLException {
        Array array = rs.getArray(column);
        var values = new ArrayList<String>();
        if (array.getArray() instanceof String[] items) {
            values.addAll(List.of(items));
        }
        return values;
    }

    @Transactional
    void change(UUID memberId, MemberAccess access) {
        var userId = jdbc.sql("select user_id from office_member where id = :id and tenant_id = app_tenant()")
            .param("id", memberId).query(String.class).optional()
            .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EQP_001, memberId));
        if (userId.equals(TenantContext.actor().id())) {
            throw new ApplicationException(ErrorCode.EQP_005);
        }
        if (access.roleId() != null && !jdbc.sql("select exists(select 1 from office_role where id = :id and tenant_id = app_tenant())")
            .param("id", access.roleId()).query(Boolean.class).single()) {
            throw new ResourceNotFoundException(ErrorCode.EQP_002, access.roleId());
        }
        var roots = access.allCompanies() ? new String[0] : access.taxIdRoots().toArray(String[]::new);
        requireKnown(roots);
        jdbc.sql("update office_member set role_id = :role, all_companies = :all where id = :id")
            .param("role", access.roleId()).param("all", access.allCompanies()).param("id", memberId)
            .update();
        jdbc.sql("delete from office_member_company where member_id = :id").param("id", memberId).update();
        jdbc.sql("""
                insert into office_member_company (member_id, tenant_id, tax_id_root)
                select :id, app_tenant(), unnest(cast(:roots as text[]))
                """)
            .param("id", memberId).param("roots", roots)
            .update();
    }

    private void requireKnown(String[] roots) {
        long known = jdbc.sql("select count(distinct tax_id_root) from company where tax_id_root = any(cast(:roots as text[]))")
            .param("roots", roots).query(Long.class).single();
        if (known != roots.length) {
            throw new ApplicationException(ErrorCode.EQP_006).at("taxIdRoots");
        }
    }
}
