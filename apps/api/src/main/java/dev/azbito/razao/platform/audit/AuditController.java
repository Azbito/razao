package dev.azbito.razao.platform.audit;

import dev.azbito.razao.platform.access.Area;
import dev.azbito.razao.platform.access.RequiresArea;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonRawValue;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Quem fez o quê. Só leitura: a trilha é escrita por gatilho no banco (V6). */
@Tag(name = "Trilha de auditoria", description = "Quem mudou o quê")
@RestController
@RequiresArea(Area.HISTORY)
class AuditController {

    private static final int PAGE_SIZE = 50;

    private final JdbcClient jdbc;

    AuditController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** @param changes {@code {"coluna": [antes, depois]}}, só em alteração */
    record AuditEntry(long id, Instant at, String userName, String record, UUID recordId, String operation,
                      @JsonRawValue @Schema(types = {"object", "null"}) @Nullable String changes) {
    }

    /** @param next passe em {@code before} para a página seguinte; nulo na última */
    record AuditPage(List<AuditEntry> items, @Nullable Long next) {
    }

    /**
     * @param recordId só o que aconteceu com um registro (documento, lançamento, nota)
     * @param before   id do último item da página anterior
     */
    @Operation(summary = "Alterações da empresa")
    @GetMapping("/api/companies/{companyId}/audit")
    @Transactional(readOnly = true)
    public AuditPage list(@PathVariable UUID companyId, @RequestParam(required = false) UUID recordId,
                          @RequestParam(required = false) Long before) {
        var items = jdbc.sql("""
                select id, at, user_name, record, record_id, operation, changes::text as changes
                  from audit_log
                 where tenant_id = app_tenant()
                   and company_id = :company
                   and (cast(:record as uuid) is null or record_id = :record)
                   and (cast(:before as bigint) is null or id < :before)
                 order by id desc
                 limit :limit
                """)
            .param("company", companyId)
            .param("record", recordId)
            .param("before", before)
            .param("limit", PAGE_SIZE + 1)
            .query((rs, _) -> new AuditEntry(rs.getLong("id"), rs.getTimestamp("at").toInstant(), rs.getString("user_name"),
                rs.getString("record"), rs.getObject("record_id", UUID.class), rs.getString("operation"), rs.getString("changes")))
            .list();
        boolean more = items.size() > PAGE_SIZE;
        var page = more ? items.subList(0, PAGE_SIZE) : items;
        return new AuditPage(page, more ? page.getLast().id() : null);
    }
}
