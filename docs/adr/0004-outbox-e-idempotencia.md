# ADR 0004: Outbox transacional e consumidores idempotentes

**Status:** aceito

## Contexto
Registrar um documento fiscal dispara contabilização e apuração. Se o documento for gravado e o
processo morrer antes de avisar os outros módulos, a contabilidade fica furada.

## Decisão
- O evento é publicado na mesma transação que grava o documento. O Spring Modulith persiste a
  publicação em `event_publication` (outbox) e só marca como concluída quando o listener termina
  sem erro.
- Publicações pendentes são reenviadas por `EventResubmission`.
- Eventos marcados com `@Externalized` também vão para o Kafka (chave = empresa, para manter a ordem).
- Todo consumidor é idempotente: na contabilidade, `UNIQUE` na origem do lançamento. A apuração do mês
  aberto nem precisa: é uma soma direta dos documentos, e só o fechamento guarda uma fotografia.
- Trabalho que depende de fora (nota sem resposta, extrato da Receita) fica em `scheduled_work`, gravado na
  mesma transação, com nova tentativa cada vez mais espaçada.

## Consequências
- Entrega pelo menos uma vez com efeito exatamente uma vez.
- Reenvio vindo de várias réplicas é seguro. Para reduzir trabalho duplicado em escala, o
  próximo passo é um lock distribuído (ShedLock) no job de reenvio.
