# Razão

Sistema contábil multi-tenant para escritórios de contabilidade, já na **Reforma Tributária do
Consumo**: cada nota fiscal registrada passa pela **Calculadora de Tributos oficial da Receita
Federal** (código aberto desde novembro de 2026), gera os lançamentos contábeis por partidas
dobradas e alimenta a apuração mensal de **CBS e IBS** com crédito e débito.

Java 25 · Spring Boot 4.1 · Spring Modulith · PostgreSQL com RLS · Kafka · Keycloak ·
Cloudflare R2 · Kubernetes (Helm, CloudNativePG, Strimzi) · Terraform · OpenTelemetry · Testcontainers ·
Next.js 16 · React 19 · Tailwind CSS 4 · Auth.js

## Estrutura

| Pasta | O que é |
|---|---|
| [`apps/api`](apps/api) | Backend: monolito modular em Java/Spring (Maven). A API REST, os testes e o `Dockerfile` da imagem. |
| [`apps/web`](apps/web) | Frontend do escritório em Next.js (App Router). BFF: fala com a API pelo servidor, com o token do usuário. |
| [`apps/calculadora`](apps/calculadora) | Imagem da Calculadora de Tributos da Receita, compilada da tag oficial. |
| [`docker`](docker) | Init do PostgreSQL e realm do Keycloak usados no compose e no kind. |
| [`deploy`](deploy) | Helm, kind, Terraform do Cloudflare R2. |
| [`docs`](docs) | ADRs, catálogo de erros e o contrato OpenAPI (`docs/openapi.json`) do qual o web gera os tipos. |

---

## Arquitetura

```mermaid
flowchart LR
    U[Contador<br/>navegador] -->|HTTPS| WEB[apps/web<br/>Next.js BFF]
    WEB -->|REST + JWT do Keycloak| API

    subgraph API[Razão - monolito modular]
        E[empresas]
        F[fiscal]
        C[contabilidade]
        A[apuracao]
        P[plataforma<br/>tenant, segurança, erros]
    end

    F -->|HTTP + retry + bulkhead| CALC[Calculadora de Tributos<br/>Receita Federal - MIT]
    F -- DocumentoFiscalRegistrado --> C
    F -- DocumentoFiscalRegistrado --> A
    A -- ApuracaoFechada --> C
    API --> PG[(PostgreSQL<br/>RLS por escritório)]
    E -->|S3 API| R2[(Cloudflare R2<br/>logos das empresas)]
    API -. outbox .-> K[[Kafka]]
```

| Módulo | Responsabilidade |
|---|---|
| `empresas` | Empresas-clientes do escritório. CNPJ validado, inclusive o **alfanumérico** (IN RFB 2.229/2024). Logo da empresa no **Cloudflare R2**. |
| `fiscal` | NF-e de entrada e saída. Chama a calculadora da Receita, guarda tributos por item com **memória de cálculo** e publica `DocumentoFiscalRegistrado`. |
| `contabilidade` | Plano de contas, lançamentos por partidas dobradas (manuais e automáticos), estorno, balancete. |
| `emissao` | Emissão de NF-e com **perfis de emissão** do escritório: o contador configura natureza, CFOP, ICMS/PIS/COFINS e IBS/CBS uma vez e emite informando só destinatário e itens. XML 4.00 com grupo IBSCBS, assinatura XMLDSig, validação contra o XSD oficial. |
| `apuracao` | Débito (vendas) menos crédito (compras) de CBS/IBS por competência, com saldo credor transportado para o mês seguinte. Publica `ApuracaoFechada`. |
| `plataforma` | Módulo aberto: tenant (`ScopedValue`), segurança, Problem Details, Kafka, armazenamento de objetos (S3/R2). |

As fronteiras são verificadas em teste (`ModularidadeTest`): acessar o `internal` de outro módulo
ou criar dependência cíclica quebra o build.

## Decisões que valem a conversa

- **Isolamento entre escritórios no banco, não no código** ([ADR 0002](docs/adr/0002-multi-tenant-com-rls.md)).
  Row Level Security do PostgreSQL em todas as tabelas multi-tenant, *fail closed*. Os repositórios
  não têm `WHERE escritorio_id`, e mesmo assim um escritório não enxerga o outro.
- **Escrituração imutável garantida pelo PostgreSQL.** O usuário da aplicação não tem `UPDATE`/`DELETE`
  em lançamentos, e uma *constraint trigger* adiada recusa no `COMMIT` qualquer lançamento com
  débito ≠ crédito, mesmo que inserido por fora da aplicação. Correção só por estorno.
- **Calculadora oficial como serviço, não reimplementada** ([ADR 0003](docs/adr/0003-calculadora-da-receita-como-servico.md)).
  A imagem é compilada da tag da Receita, a chamada fica fora da transação do banco e o cliente
  usa `@Retryable` e `@ConcurrencyLimit` nativos do Spring Framework 7.
- **Outbox + consumidores idempotentes** ([ADR 0004](docs/adr/0004-outbox-e-idempotencia.md)).
  O documento e o evento são gravados na mesma transação. Reentrega não duplica lançamento
  (`UNIQUE` em origem) nem apuração (`INSERT ... ON CONFLICT` + `SELECT ... FOR UPDATE`).
- **Java 25 de verdade:** `ScopedValue` para o tenant (sem `ThreadLocal` vazando entre requisições),
  virtual threads, records em toda a borda.
- **Imagens no Cloudflare R2, nunca no banco** ([ADR 0005](docs/adr/0005-imagens-no-cloudflare-r2.md)).
  Bucket privado com URL assinada de 10 minutos (ou CDN, se houver domínio). Tipo detectado pelos
  bytes, não pela extensão (SVG recusado por risco de XSS). Chaves separadas por escritório.
  MinIO faz o papel do R2 no compose e nos testes, e o bucket de produção sai do Terraform.
- **Emissão de NF-e com perfis** ([ADR 0006](docs/adr/0006-emissao-de-nfe.md)). O contador configura
  o perfil uma vez no escritório e emite mandando só destinatário e itens. XML do leiaute 4.00 com o
  grupo IBSCBS da reforma, assinatura XMLDSig e validação contra os **XSD oficiais**, tudo com a
  biblioteca padrão do Java. Numeração sem buracos com `SELECT ... FOR UPDATE`; nota rejeitada não
  consome número. A SEFAZ é uma porta: hoje um autorizador simulado com os códigos de rejeição oficiais.
- **Monolito modular** ([ADR 0001](docs/adr/0001-monolito-modular.md)): consistência de um banco só,
  com eventos já externalizados para Kafka caso um módulo precise virar serviço.

## Como rodar

### Testes
Três camadas:

| Camada | Comando | O que roda de verdade |
|---|---|---|
| Unidade | `cd apps/api && ./mvnw test` | Regras puras: partidas dobradas, apuração, CNPJ, conversão da resposta da calculadora, XML da NF-e contra o XSD oficial, assinatura e regras da SEFAZ simulada, aplicação do perfil de emissão |
| Integração | `cd apps/api && ./mvnw verify` | `FluxoContabilIT`: Spring + PostgreSQL + Kafka (Testcontainers). Calculadora e login simulados |
| Ponta a ponta | `docker compose up -d --build --wait razao`<br>`cd apps/api && ./mvnw -Pe2e verify` | `RazaoE2E`: o sistema no ar, testado só pela API HTTP. Calculadora **real** da Receita, login **real** no Keycloak, Postgres e Kafka |

Os testes e2e conferem os valores de tributo contra o exemplo publicado na documentação da própria
calculadora (curso de R$ 1.200 com redução de 60% → CBS R$ 42,24). Também cobrem crédito maior que
débito virando saldo credor, a compensação no fechamento, os eventos no Kafka, a rejeição da
calculadora (422 com a mensagem da Receita), NF-e duplicada, estorno e segurança (401, 403 e
isolamento entre escritórios). No CI eles rodam num job próprio que sobe o compose.

### Docker Compose
```bash
docker compose up --build
```
- API: http://localhost:8080/swagger-ui.html
- Calculadora da Receita: http://localhost:8081/api/swagger-ui.html
- Keycloak: http://localhost:8180 (admin/admin). Usuários: `contador.tatui`, `auditor.tatui`, `contador.curitiba` (senha `razao`)
- Grafana (traces, métricas, logs): http://localhost:3001
- MinIO, no lugar do R2: http://localhost:9001 (razao / razao-secret)

Depois é só seguir [`apps/api/http/razao.http`](apps/api/http/razao.http) (IntelliJ ou VS Code REST Client).

### Frontend (apps/web)
Com o compose no ar (API e Keycloak):
```bash
pnpm install
cp apps/web/.env.example apps/web/.env.local   # e gere o AUTH_SECRET: npx auth secret
pnpm dev                                        # http://localhost:3000
```
Entre com `contador.tatui` / `razao`. O cliente `razao-web` já vem no realm do Keycloak.
Telas: empresas, configuração de emissão, perfis de emissão, emissão de NF-e com prévia dos
tributos, notas emitidas (download do XML), documentos, lançamentos, balancete e apuração.
Os tipos da API são gerados do contrato: `pnpm api:gen` (ou `pnpm --filter web api:gen:live` com a API no ar).

### Kubernetes local (kind)
```bash
./deploy/kind/up.sh
```
Instala os operadores **CloudNativePG** (PostgreSQL com failover) e **Strimzi** (Kafka KRaft),
sobe Keycloak e MinIO e instala o chart [`deploy/helm/razao`](deploy/helm/razao), que inclui:
Deployment com probes do Actuator e *graceful shutdown*, HPA, PDB, `topologySpreadConstraints`,
`readOnlyRootFilesystem`, NetworkPolicy (só a API fala com a calculadora), cluster CNPG com papéis
gerenciados, `KafkaTopic` declarativos e ServiceMonitor opcional.

### Cloudflare R2 (produção)
O bucket é criado com Terraform em [`deploy/terraform/cloudflare-r2`](deploy/terraform/cloudflare-r2),
com domínio público opcional para servir as imagens pela CDN. As chaves S3 vão num Secret, e o
endpoint vai em `storage.*` no Helm.

## API

| Método | Rota | Papel |
|---|---|---|
| `POST` | `/api/companies` | CONTADOR |
| `GET` | `/api/companies`, `/api/companies/{id}` | CONTADOR, AUDITOR |
| `POST` | `/api/companies/{id}/documents` | CONTADOR |
| `GET` | `/api/companies/{id}/documents?period=2027-03`, `/api/documents/{id}` | CONTADOR, AUDITOR |
| `POST` | `/api/companies/{id}/journal-entries` | CONTADOR |
| `POST` | `/api/journal-entries/{id}/reversal` | CONTADOR |
| `GET` | `/api/companies/{id}/journal-entries?from=&to=` | CONTADOR, AUDITOR |
| `GET` | `/api/companies/{id}/trial-balance?from=&to=` | CONTADOR, AUDITOR |
| `GET` | `/api/companies/{id}/tax-periods/{AAAA-MM}` | CONTADOR, AUDITOR |
| `POST` | `/api/companies/{id}/tax-periods/{AAAA-MM}/close` | CONTADOR |
| `GET` | `/api/chart-of-accounts` | CONTADOR, AUDITOR |
| `GET` | `/api/error-codes` | público |
| `POST`, `GET` | `/api/invoice-profiles` | CONTADOR (`GET`: também AUDITOR) |
| `GET`, `PUT`, `DELETE` | `/api/invoice-profiles/{id}` | CONTADOR (`GET`: também AUDITOR) |
| `GET`, `PUT` | `/api/companies/{id}/invoice-settings` | CONTADOR (`GET`: também AUDITOR) |
| `POST` | `/api/companies/{id}/invoices/preview` → perfil aplicado e tributos, sem emitir | CONTADOR |
| `POST` | `/api/companies/{id}/invoices` → emite NF-e | CONTADOR |
| `GET` | `/api/companies/{id}/invoices?period=AAAA-MM`, `/api/invoices/{id}` | CONTADOR, AUDITOR |
| `GET` | `/api/invoices/{id}/xml` → nfeProc (NF-e + protocolo) | CONTADOR, AUDITOR |
| `PUT` | `/api/companies/{id}/logo` (multipart, campo `file`) | CONTADOR |
| `GET` | `/api/companies/{id}/logo` → URL para exibir | CONTADOR, AUDITOR |
| `DELETE` | `/api/companies/{id}/logo` | CONTADOR |

Erros seguem a RFC 9457 (Problem Details), sempre com um `code` estável (`EMP-001`, `FIS-002`,
`CTB-002`...) e mensagem traduzida pelo `Accept-Language` (**pt-BR**, **en**, **es**), inclusive
nos 401/403 da camada de segurança e nas mensagens do Bean Validation. Catálogo completo em
[`docs/erros.md`](docs/erros.md) e em `GET /api/error-codes`. Rejeições da calculadora da Receita
voltam como `FIS-002`, com os erros por item em `details`.

## Limitações conhecidas e roadmap

- O plano de contas e as regras de contabilização são **didáticos**. Em produção, cada escritório
  parametriza o seu, e um contador precisa validar o mapeamento.
- A partir de 2027 a calculadora exige as alíquotas nominais na entrada. Enquanto não há alíquotas
  oficiais publicadas, o sistema usa as dos exemplos da Receita e marca o cálculo como **simulado**.
- A emissão de NF-e fala com uma **SEFAZ simulada** e assina com um certificado autoassinado de
  desenvolvimento. Para produção faltam o adaptador SOAP real com o A1 de cada empresa, cancelamento,
  carta de correção, inutilização e DIFAL (ver ADR 0006).
- Próximos passos: Simples Nacional (`calculadora-rtc-simples-nacional`), importação de XML de NF-e,
  eventos da NF-e (cancelamento, CC-e), DANFE em PDF, DRE e ShedLock no reenvio de eventos.

## Créditos

A Calculadora de Tributos é da Secretaria Especial da Receita Federal do Brasil, licença MIT:
[ReceitaFederal/calculadora-rtc-regime-regular](https://github.com/ReceitaFederal/calculadora-rtc-regime-regular).
Este repositório não copia o código dela: a imagem é compilada a partir da tag oficial.

Os XSD da NF-e (`apps/api/src/main/resources/nfe/schemas`) são os publicados no Portal Nacional da NF-e,
na versão com os grupos da reforma tributária, obtidos de [Samuel-Oliveira/Java_NFe](https://github.com/Samuel-Oliveira/Java_NFe) (MIT).
