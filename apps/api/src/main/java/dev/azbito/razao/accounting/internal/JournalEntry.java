package dev.azbito.razao.accounting.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import org.springframework.data.domain.Persistable;

/**
 * Lançamento contábil (aggregate root). Invariante: soma dos débitos = soma dos créditos.
 * <p>
 * Imutável: não existe update nem delete. Erro se corrige com estorno, que gera um lançamento
 * espelhado e preserva a trilha de auditoria, como manda a boa prática contábil.
 * O par (origin, originId) é único no banco, o que torna o consumo de eventos idempotente.
 */
@Entity
@Table(name = "journal_entry")
class JournalEntry implements Persistable<UUID> {

    /** Tamanho da coluna historico. */
    static final int MEMO_SIZE = 500;

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "company_id", nullable = false, updatable = false)
    private UUID companyId;

    @Column(nullable = false, updatable = false)
    private LocalDate postedOn;

    @Column(nullable = false, updatable = false)
    private String memo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private EntryOrigin origin;

    @Column(name = "origin_id", updatable = false)
    private UUID originId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "entry", cascade = CascadeType.PERSIST)
    private List<JournalEntryLine> lines = new ArrayList<>();

    /** ID atribuído no código e sem @Version: diz ao Spring Data para usar persist (INSERT direto), não merge. */
    @Transient
    private boolean unsaved = true;

    protected JournalEntry() {
    }

    @PostLoad
    @PostPersist
    void markPersisted() {
        unsaved = false;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return unsaved;
    }

    static JournalEntry create(UUID tenantId, UUID companyId, LocalDate postedOn, String memo,
                           EntryOrigin origin, UUID originId, List<EntryLine> newLines) {
        var lines = newLines.stream().filter(p -> !p.zero()).toList();
        validate(lines);

        var l = new JournalEntry();
        l.id = UUID.randomUUID();
        l.tenantId = tenantId;
        l.companyId = companyId;
        l.postedOn = postedOn;
        l.memo = memo;
        l.origin = origin;
        l.originId = origin == EntryOrigin.MANUAL ? l.id : originId;
        l.createdAt = Instant.now();
        lines.forEach(p -> l.lines.add(new JournalEntryLine(l, tenantId, p)));
        return l;
    }

    static void validate(List<EntryLine> lines) {
        if (lines.size() < 2) {
            throw new BusinessRuleException(ErrorCode.CTB_003);
        }
        if (lines.stream().anyMatch(p -> p.amount().signum() < 0)) {
            throw new BusinessRuleException(ErrorCode.CTB_004);
        }
        BigDecimal debits = sum(lines, EntrySide.D);
        BigDecimal credits = sum(lines, EntrySide.C);
        if (debits.signum() == 0 || credits.signum() == 0) {
            throw new BusinessRuleException(ErrorCode.CTB_005);
        }
        if (debits.compareTo(credits) != 0) {
            // Valores como texto: o MessageFormat formataria números conforme o idioma e cortaria os centavos.
            throw new BusinessRuleException(ErrorCode.CTB_002, debits.toPlainString(), credits.toPlainString());
        }
    }

    /** Gera o lançamento inverso. O original continua lá, como manda a trilha de auditoria. */
    JournalEntry reverse(LocalDate postedOn, String reason) {
        if (origin == EntryOrigin.REVERSAL) {
            throw new BusinessRuleException(ErrorCode.CTB_006);
        }
        var reversedLines = lines.stream()
            .map(p -> new EntryLine(p.account(), p.side().reversed(), p.amount()))
            .toList();
        return create(tenantId, companyId, postedOn, reversalMemo(reason), EntryOrigin.REVERSAL, id, reversedLines);
    }

    /** Diz o que foi estornado como o contador reconhece; o id do original fica em {@code originId}. */
    private String reversalMemo(String reason) {
        String start = "Estorno de ";
        String end = " (" + postedOn.format(DAY) + "): " + reason;
        int namespace = MEMO_SIZE - start.length() - end.length();
        return start + (memo.length() <= namespace ? memo : memo.substring(0, namespace - 1) + "…") + end;
    }

    private static BigDecimal sum(List<EntryLine> lines, EntrySide side) {
        return lines.stream().filter(p -> p.side() == side).map(EntryLine::amount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    static String truncate(String memo) {
        return memo.length() <= MEMO_SIZE ? memo : memo.substring(0, MEMO_SIZE - 1) + "…";
    }

    JournalEntryView view() {
        return new JournalEntryView(id, companyId, postedOn, memo, origin, originId,
            lines.stream().map(p -> new JournalEntryView.LineView(p.account(), p.side(), p.amount())).toList());
    }

    UUID id() {
        return id;
    }

    LocalDate postedOn() {
        return postedOn;
    }

    String memo() {
        return memo;
    }

    EntryOrigin origin() {
        return origin;
    }

    UUID companyId() {
        return companyId;
    }

    List<JournalEntryLine> lines() {
        return List.copyOf(lines);
    }
}
