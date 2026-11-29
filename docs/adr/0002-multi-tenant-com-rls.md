# ADR 0002: Isolamento entre escritórios com Row Level Security do PostgreSQL

**Status:** aceito

## Contexto
Cada escritório contábil (tenant) vê só as próprias empresas e lançamentos. Filtrar por
`escritorio_id` em cada query depende de nenhum desenvolvedor esquecer um `WHERE`, e um
esquecimento vaza dados fiscais de terceiros.

## Decisão
- Toda tabela multi-tenant tem `escritorio_id` e uma política RLS
  `USING (escritorio_id = app_escritorio()) WITH CHECK (...)`, com `FORCE ROW LEVEL SECURITY`.
- O escritório vem do claim `escritorio_id` do JWT (grupo do Keycloak), é ligado num
  `ScopedValue` (Java 25) e gravado em `app.escritorio_id` quando a conexão sai do pool
  (`TenantAwareDataSource`).
- Sem escritório ligado, o valor é vazio, a função devolve `NULL` e nenhuma linha passa (fail closed).
- Dois papéis no banco: `razao_owner` (migrations) e `razao_app` (aplicação, sem BYPASSRLS).
- `razao_app` não tem `UPDATE`/`DELETE` em `lancamento` e `partida`: a imutabilidade da
  escrituração é garantida pelo banco, não só pelo código.

## Consequências
- Os repositórios não filtram por tenant e mesmo SQL escrito à mão respeita o isolamento.
- Listeners assíncronos precisam ligar o tenant **antes** de abrir a transação (a conexão é
  obtida no início dela). Por isso eles usam `@Async @TransactionalEventListener` e chamam um
  serviço `@Transactional`, em vez de `@ApplicationModuleListener`.
- Um `set_config` extra por checkout de conexão: custo desprezível perto do ganho de segurança.
- Testado de ponta a ponta em `FluxoContabilIT` (outro escritório recebe 404; conexão sem
  tenant não vê nenhuma linha; `UPDATE` em lançamento é negado).
