package dev.azbito.razao.contabilidade.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Conta do plano de contas referencial (global, somente leitura, carregado pela migration). */
@Entity
@Table(name = "conta")
class Conta {

    @Id
    private String codigo;

    @Column(nullable = false)
    private String nome;

    /** ATIVO, PASSIVO, PATRIMONIO_LIQUIDO, RECEITA, DESPESA */
    @Column(nullable = false)
    private String grupo;

    /** DEVEDORA ou CREDORA */
    @Column(nullable = false)
    private String natureza;

    /** Só conta analítica recebe lançamento; sintética só agrupa. */
    @Column(nullable = false)
    private boolean analitica;

    protected Conta() {
    }

    String codigo() {
        return codigo;
    }

    boolean analitica() {
        return analitica;
    }

    ContaView view() {
        return new ContaView(codigo, nome, grupo, natureza, analitica);
    }

    record ContaView(String codigo, String nome, String grupo, String natureza, boolean analitica) {
    }
}
