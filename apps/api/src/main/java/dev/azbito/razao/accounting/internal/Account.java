package dev.azbito.razao.accounting.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Conta do plano de contas referencial (global, somente leitura, carregado pela migration). */
@Entity
@Table(name = "account")
class Account {

    enum Category { ASSET, LIABILITY, EQUITY, REVENUE, EXPENSE }

    /** O lado que aumenta o saldo da conta. */
    enum NormalSide { DEBIT, CREDIT }

    @Id
    private String code;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Category category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private NormalSide normalSide;

    /** Só conta analítica recebe lançamento; sintética só agrupa. */
    @Column(nullable = false)
    private boolean postable;

    protected Account() {
    }

    String code() {
        return code;
    }

    boolean postable() {
        return postable;
    }

    AccountView view() {
        return new AccountView(code, name, category, normalSide, postable);
    }

    record AccountView(String code, String name, Category category, NormalSide normalSide, boolean postable) {
    }
}
