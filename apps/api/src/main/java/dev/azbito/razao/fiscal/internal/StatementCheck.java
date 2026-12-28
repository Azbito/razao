package dev.azbito.razao.fiscal.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.fiscal.AuthorityStatement;
import dev.azbito.razao.fiscal.OperationType;
import dev.azbito.razao.fiscal.PeriodGuard;
import dev.azbito.razao.platform.clock.BusinessCalendar;
import dev.azbito.razao.platform.tenancy.TenantContext;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Guarda o extrato da Receita e compara com as notas registradas, pela chave de acesso. */
@Component
class StatementCheck implements AuthorityStatement {

    /**
     * Junta os dois lados. Nota emitida depois do extrato fica de fora: a Receita ainda não tinha como
     * saber dela.
     */
    private static final String COMPARED = """
        with ours as (
            select id, company_id, access_key, model, number, counterparty_name, issued_at, period, cbs, credit_status
              from tax_document
             where company_id in (:companies) and type = :type and status = 'ACTIVE' and taxes_due
               and access_key is not null and issued_at <= :generated
        ), theirs as (
            select * from authority_statement_line where tax_id_root = :root and type = :type
        ), compared as (
            select coalesce(t.access_key, o.access_key) as access_key, o.id as document_id, o.number, o.counterparty_name,
                   coalesce(t.model, o.model) as model, coalesce(o.issued_at, t.issued_at) as issued_at,
                   coalesce(t.period, o.period) as period, o.cbs, o.credit_status, t.assessed, t.settled, t.pending,
                   case when t.access_key is null then 'MISSING_THERE'
                        when o.id is null then 'MISSING_HERE'
                        when t.assessed <> o.cbs then 'DIFFERENT'
                        else 'MATCHED' end as outcome
              from ours o full join theirs t on t.access_key = o.access_key
        )
        """;

    private final JdbcClient jdbc;
    private final CompanyDirectory companies;
    private final TaxDocumentRepository documents;
    private final PeriodGuard periods;
    private final BusinessCalendar calendar;
    private final ApplicationEventPublisher events;

    StatementCheck(JdbcClient jdbc, CompanyDirectory companies, TaxDocumentRepository documents, PeriodGuard periods,
                   BusinessCalendar calendar, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.companies = companies;
        this.documents = documents;
        this.periods = periods;
        this.calendar = calendar;
        this.events = events;
    }

    /** MATCHED bate; DIFFERENT tem valor diferente; MISSING_HERE só a Receita tem; MISSING_THERE só nós temos. */
    enum Outcome { MATCHED, DIFFERENT, MISSING_HERE, MISSING_THERE }

    /**
     * @param cbs      CBS da nota registrada aqui
     * @param assessed CBS que a Receita apurou
     * @param settled  crédito já liberado (compra) ou débito já pago (venda)
     * @param pending  crédito ainda preso (compra) ou débito em aberto (venda)
     */
    record ComparedDocument(String accessKey, Outcome outcome, YearMonth period, @Nullable String model, @Nullable UUID documentId,
                            @Nullable String number, @Nullable String counterpartyName, @Nullable OffsetDateTime issuedAt,
                            TaxDocument.@Nullable CreditStatus creditStatus, @Nullable BigDecimal cbs,
                            @Nullable BigDecimal assessed, @Nullable BigDecimal settled, @Nullable BigDecimal pending) {
    }

    /**
     * @param generatedAt quando a Receita gerou o extrato; nulo se nunca foi consultada
     * @param total       notas neste filtro
     */
    record Comparison(@Nullable Instant generatedAt, Map<Outcome, Integer> counts, List<ComparedDocument> items, int page, int size,
                      long total) {
    }

    @Transactional(readOnly = true)
    Comparison compare(UUID companyId, OperationType type, @Nullable Outcome outcome, int page, int size) {
        var company = companies.require(companyId);
        var counts = new EnumMap<Outcome, Integer>(Outcome.class);
        Arrays.stream(Outcome.values()).forEach(o -> counts.put(o, 0));
        Optional<Instant> generatedAt = generatedAt(company.taxIdRoot(), type);
        if (generatedAt.isEmpty()) {
            return new Comparison(null, counts, List.of(), page, size, 0);
        }
        var scope = scope(company, type, generatedAt.get());
        jdbc.sql(COMPARED + "select outcome, count(*) as documents from compared group by outcome").params(scope)
            .query((rs, _) -> counts.put(Outcome.valueOf(rs.getString("outcome")), rs.getInt("documents"))).list();
        var items = jdbc.sql(COMPARED + """
                select * from compared
                 where cast(:outcome as text) is null or outcome = :outcome
                 order by case outcome when 'MISSING_HERE' then 1 when 'DIFFERENT' then 2 when 'MISSING_THERE' then 3 else 4 end,
                          issued_at desc nulls last, access_key
                 limit :size offset :offset
                """)
            .params(scope)
            .param("outcome", outcome == null ? null : outcome.name())
            .param("size", size)
            .param("offset", (long) page * size)
            .query((rs, _) -> compared(rs)).list();
        long total = outcome == null ? counts.values().stream().mapToLong(Integer::longValue).sum() : counts.get(outcome);
        return new Comparison(generatedAt.get(), counts, items, page, size, total);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public int replace(UUID companyId, OperationType type, Instant generatedAt, List<Line> lines) {
        var company = companies.require(companyId);
        jdbc.sql("delete from authority_statement where tax_id_root = :root and type = :type")
            .param("root", company.taxIdRoot()).param("type", type.name()).update();
        jdbc.sql("""
                insert into authority_statement (tenant_id, tax_id_root, type, generated_at)
                values (:tenant, :root, :type, :generated)
                """)
            .param("tenant", TenantContext.require()).param("root", company.taxIdRoot()).param("type", type.name())
            .param("generated", java.sql.Timestamp.from(generatedAt)).update();
        insert(company, type, byKey(lines));
        return type == OperationType.PURCHASE ? confirmReleasedCredits(company) : 0;
    }

    /** A mesma chave pode vir em mais de uma linha (a nota e os eventos dela): aqui vira uma só. */
    private static Collection<Line> byKey(List<Line> lines) {
        return lines.stream().filter(l -> l.accessKey() != null && !l.accessKey().isBlank())
            .collect(Collectors.toMap(Line::accessKey, Function.identity(), (a, b) -> new Line(
                a.period().isBefore(b.period()) ? a.period() : b.period(), a.model() == null ? b.model() : a.model(), a.accessKey(),
                a.issuedAt() == null ? b.issuedAt() : a.issuedAt(), a.assessed().add(b.assessed()), a.settled().add(b.settled()),
                a.pending().add(b.pending()))))
            .values();
    }

    private void insert(CompanyInfo company, OperationType type, Collection<Line> lines) {
        jdbc.sql("""
                insert into authority_statement_line (tenant_id, tax_id_root, type, access_key, model, period, issued_at,
                                                      assessed, settled, pending)
                select :tenant, :root, :type, l.* from unnest(cast(:keys as text[]), cast(:models as text[]), cast(:periods as date[]),
                    cast(:issued as timestamptz[]), cast(:assessed as numeric[]), cast(:settled as numeric[]),
                    cast(:pending as numeric[])) as l
                """)
            .param("tenant", TenantContext.require()).param("root", company.taxIdRoot()).param("type", type.name())
            .param("keys", array(lines, Line::accessKey))
            .param("models", array(lines, Line::model))
            .param("periods", array(lines, l -> l.period().atDay(1).toString()))
            .param("issued", array(lines, l -> l.issuedAt() == null ? null : l.issuedAt().toString()))
            .param("assessed", array(lines, l -> l.assessed().toPlainString()))
            .param("settled", array(lines, l -> l.settled().toPlainString()))
            .param("pending", array(lines, l -> l.pending().toPlainString()))
            .update();
    }

    private record Released(UUID documentId, YearMonth period, BigDecimal cbs) {
    }

    /**
     * Confirma as compras que a Receita já liberou por inteiro. A liberada só em parte continua pendente:
     * o resto vai aparecer num extrato futuro.
     * <p>
     * A Receita responde só pela CBS. O IBS é do Comitê Gestor, que ainda não tem consulta: aqui ele
     * acompanha a CBS, na mesma proporção.
     */
    private int confirmReleasedCredits(CompanyInfo company) {
        var ids = establishments(company);
        var released = jdbc.sql("""
                select d.id, l.period, l.settled
                  from tax_document d
                  join authority_statement_line l on l.access_key = d.access_key and l.tax_id_root = :root and l.type = 'PURCHASE'
                 where d.company_id in (:companies) and d.type = 'PURCHASE' and d.status = 'ACTIVE' and d.credit_status = 'PENDING'
                   and l.settled > 0 and l.pending = 0
                """)
            .param("root", company.taxIdRoot()).param("companies", ids)
            .query((rs, _) -> new Released(rs.getObject("id", UUID.class),
                YearMonth.from(rs.getObject("period", LocalDate.class)), rs.getBigDecimal("settled")))
            .list();
        if (released.isEmpty()) {
            return 0;
        }
        var byId = documents.findAllById(released.stream().map(Released::documentId).toList()).stream()
            .collect(Collectors.toMap(TaxDocument::id, Function.identity()));
        // Uma consulta por mês, não por nota.
        var openPeriods = new HashMap<List<Object>, YearMonth>();
        for (Released credit : released) {
            var document = byId.get(credit.documentId());
            YearMonth from = credit.period().isBefore(document.period()) ? document.period() : credit.period();
            YearMonth period = openPeriods.computeIfAbsent(List.of(document.companyId(), from),
                _ -> periods.firstOpenFrom(document.companyId(), from));
            document.confirmCredit(period, TaxDocument.CreditSource.TAX_AUTHORITY, credit.cbs(), document.ibsFor(credit.cbs()));
            events.publishEvent(document.creditEvent(calendar.postingDay(period), true));
        }
        return released.size();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Line> expected(UUID companyId, OperationType type) {
        return jdbc.sql("""
                select access_key, model, period, issued_at, cbs from tax_document
                 where company_id in (:companies) and type = :type and status = 'ACTIVE' and taxes_due and access_key is not null
                 order by issued_at, id
                """)
            .param("companies", establishments(companies.require(companyId))).param("type", type.name())
            .query((rs, _) -> {
                BigDecimal cbs = rs.getBigDecimal("cbs");
                BigDecimal zero = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
                boolean purchase = type == OperationType.PURCHASE;
                return new Line(YearMonth.from(rs.getObject("period", LocalDate.class)), rs.getString("model"),
                    rs.getString("access_key"), rs.getObject("issued_at", OffsetDateTime.class), cbs,
                    purchase ? cbs : zero, purchase ? zero : cbs);
            }).list();
    }

    private Optional<Instant> generatedAt(String root, OperationType type) {
        return jdbc.sql("select generated_at from authority_statement where tax_id_root = :root and type = :type")
            .param("root", root).param("type", type.name())
            .query((rs, _) -> rs.getTimestamp("generated_at").toInstant()).optional();
    }

    private Map<String, Object> scope(CompanyInfo company, OperationType type, Instant generatedAt) {
        return Map.of("companies", establishments(company), "root", company.taxIdRoot(), "type", type.name(),
            "generated", java.sql.Timestamp.from(generatedAt));
    }

    private List<UUID> establishments(CompanyInfo company) {
        return companies.establishments(company.id()).stream().map(CompanyInfo::id).toList();
    }

    private static ComparedDocument compared(ResultSet rs) throws SQLException {
        String credit = rs.getString("credit_status");
        return new ComparedDocument(rs.getString("access_key"), Outcome.valueOf(rs.getString("outcome")),
            YearMonth.from(rs.getObject("period", LocalDate.class)), rs.getString("model"), rs.getObject("document_id", UUID.class),
            rs.getString("number"), rs.getString("counterparty_name"), rs.getObject("issued_at", OffsetDateTime.class),
            credit == null ? null : TaxDocument.CreditStatus.valueOf(credit), rs.getBigDecimal("cbs"),
            rs.getBigDecimal("assessed"), rs.getBigDecimal("settled"), rs.getBigDecimal("pending"));
    }

    private static String[] array(Collection<Line> lines, Function<Line, @Nullable String> field) {
        return lines.stream().map(field).toArray(String[]::new);
    }
}
