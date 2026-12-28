package dev.azbito.razao.accounting.internal;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "journal_entry_line")
class JournalEntryLine {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "entry_id", nullable = false, updatable = false)
    private JournalEntry entry;

    @Column(name = "account_code", nullable = false, updatable = false)
    private String account;

    /** Enum de uma letra viraria char(1) no Hibernate; a coluna é varchar(1). */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, updatable = false, length = 1)
    private EntrySide side;

    @Column(nullable = false, updatable = false)
    private BigDecimal amount;

    protected JournalEntryLine() {
    }

    JournalEntryLine(JournalEntry entry, UUID tenantId, EntryLine p) {
        this.id = UUID.randomUUID();
        this.entry = entry;
        this.tenantId = tenantId;
        this.account = p.account();
        this.side = p.side();
        this.amount = p.amount();
    }

    String account() {
        return account;
    }

    EntrySide side() {
        return side;
    }

    BigDecimal amount() {
        return amount;
    }
}
