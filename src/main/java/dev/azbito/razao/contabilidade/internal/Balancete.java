package dev.azbito.razao.contabilidade.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Balancete de verificação. Query de leitura em SQL puro (CQRS leve): agregação no banco,
 * sem carregar entidades. Uma única passada com agregação condicional separa o movimento
 * anterior ao período do movimento do período. O saldo respeita a natureza da conta
 * (devedora: débitos - créditos; credora: créditos - débitos).
 */
@Component
class Balancete {

    private final JdbcClient jdbc;

    Balancete(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record Linha(String conta, String nome, String natureza,
                 BigDecimal saldoAnterior, BigDecimal debitos, BigDecimal creditos, BigDecimal saldoFinal) {
    }

    record Resultado(UUID empresaId, LocalDate inicio, LocalDate fim, List<Linha> contas,
                     BigDecimal totalDebitos, BigDecimal totalCreditos, boolean balanceado) {
    }

    @Transactional(readOnly = true)
    Resultado gerar(UUID empresaId, LocalDate inicio, LocalDate fim) {
        List<Linha> linhas = jdbc.sql("""
                with movimento as (
                    select p.conta_codigo,
                           sum(case when l.data <  :inicio and p.tipo = 'D' then p.valor else 0 end) as deb_ant,
                           sum(case when l.data <  :inicio and p.tipo = 'C' then p.valor else 0 end) as cred_ant,
                           sum(case when l.data >= :inicio and p.tipo = 'D' then p.valor else 0 end) as deb,
                           sum(case when l.data >= :inicio and p.tipo = 'C' then p.valor else 0 end) as cred
                      from lancamento l
                      join partida p on p.lancamento_id = l.id
                     where l.empresa_id = :empresa
                       and l.data <= :fim
                     group by p.conta_codigo
                )
                select c.codigo, c.nome, c.natureza,
                       case when c.natureza = 'DEVEDORA' then m.deb_ant - m.cred_ant else m.cred_ant - m.deb_ant end as saldo_anterior,
                       m.deb, m.cred,
                       case when c.natureza = 'DEVEDORA' then (m.deb_ant + m.deb) - (m.cred_ant + m.cred)
                            else (m.cred_ant + m.cred) - (m.deb_ant + m.deb) end as saldo_final
                  from movimento m
                  join conta c on c.codigo = m.conta_codigo
                 order by c.codigo
                """)
            .param("empresa", empresaId)
            .param("inicio", inicio)
            .param("fim", fim)
            .query((rs, i) -> new Linha(
                rs.getString("codigo"), rs.getString("nome"), rs.getString("natureza"),
                rs.getBigDecimal("saldo_anterior"), rs.getBigDecimal("deb"), rs.getBigDecimal("cred"),
                rs.getBigDecimal("saldo_final")))
            .list();

        BigDecimal debitos = linhas.stream().map(Linha::debitos).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal creditos = linhas.stream().map(Linha::creditos).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Resultado(empresaId, inicio, fim, linhas, debitos, creditos, debitos.compareTo(creditos) == 0);
    }
}
