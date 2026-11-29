# ADR 0004: Outbox transacional e consumidores idempotentes

**Status:** aceito

## Contexto
Registrar um documento fiscal dispara contabilização e apuração. Se o documento for gravado e o
processo morrer antes de avisar os outros módulos, a contabilidade fica furada.

## Decisão
- O evento é publicado na mesma transação que grava o documento. O Spring Modulith persiste a
  publicação em `event_publication` (outbox) e só marca como concluída quando o listener termina
  sem erro.
- Publicações pendentes são reenviadas por `ReenvioDeEventos`.
- Eventos marcados com `@Externalized` também vão para o Kafka (chave = empresa, para manter a ordem).
- Todo consumidor é idempotente:
  - contabilidade: `UNIQUE (escritorio_id, origem, origem_id)` em `lancamento`;
  - apuração: `INSERT ... ON CONFLICT DO NOTHING` em `apuracao_documento`, mais
    `SELECT ... FOR UPDATE` na apuração para serializar notas da mesma empresa processadas em paralelo.

## Consequências
- Entrega pelo menos uma vez com efeito exatamente uma vez.
- Reenvio vindo de várias réplicas é seguro. Para reduzir trabalho duplicado em escala, o
  próximo passo é um lock distribuído (ShedLock) no job de reenvio.
