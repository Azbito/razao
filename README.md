# Razão

Sistema contábil multi-tenant para escritórios de contabilidade, já na **Reforma Tributária do
Consumo**. Emite **NF-e** e **NFS-e**, importa as notas de compra, calcula cada uma na **Calculadora de
Tributos oficial da Receita Federal**, gera os lançamentos por partidas dobradas e apura **CBS e IBS** do
mês, conferindo o resultado com a apuração assistida da Receita.

Java 25 · Spring Boot 4.1 · Spring Modulith · PostgreSQL com RLS · Kafka · Keycloak ·
Cloudflare R2 · Kubernetes (Helm, CloudNativePG, Strimzi) · Terraform · OpenTelemetry · Testcontainers ·
Next.js 16 · React 19 · Tailwind CSS 4 · Auth.js

> De fábrica, SEFAZ, emissor nacional da NFS-e e Receita são **simulados**: nada sai de verdade até você
> ligar. Veja [Ligar a emissão de verdade](#ligar-a-emissão-de-verdade).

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
        E[companies]
        I[invoicing]
        F[fiscal]
        C[accounting]
        A[taxperiod]
        R[taxauthority]
        P[platform<br/>tenant, segurança, erros, fila]
    end

    I -->|SOAP + certificado A1| SEFAZ[SEFAZ dos estados]
    I -->|REST + certificado A1| SEFIN[Sistema nacional<br/>da NFS-e]
    R -->|API assíncrona| RFB[Receita Federal<br/>apuração assistida]
    F -->|HTTP + retry + bulkhead| CALC[Calculadora de Tributos<br/>Receita Federal - MIT]
    I --> F
    R --> F
    F -- TaxDocumentRegistered --> C
    F -- TaxDocumentRegistered --> A
    A -- TaxPeriodClosed --> C
    API --> PG[(PostgreSQL<br/>RLS por escritório)]
    E -->|S3 API| R2[(Cloudflare R2<br/>logos das empresas)]
    API -. outbox .-> K[[Kafka]]
```

| Módulo | Responsabilidade |
|---|---|
| `companies` | Empresas-clientes do escritório. CNPJ validado, inclusive o **alfanumérico** (IN RFB 2.229/2024), matriz e filiais, regime. Logo no **Cloudflare R2**. |
| `invoicing` | Emissão, cancelamento e PDF de **NF-e** (perfil de emissão do escritório, XML 4.00 com IBSCBS, DIFAL, carta de correção, DANFE) e de **NFS-e** nacional (cadastro de serviços, DPS, retenções, DANFSe). Certificado A1 de cada empresa, cifrado. |
| `fiscal` | Documentos de venda e de compra, digitados, emitidos aqui ou importados do XML. Chama a calculadora da Receita, guarda os tributos por item com a **memória de cálculo** e controla o crédito das compras. |
| `accounting` | Plano de contas, lançamentos por partidas dobradas (manuais e automáticos), estorno, balancete. |
| `taxperiod` | Débito menos crédito de CBS e IBS por mês e por raiz do CNPJ, com saldo credor transportado. Fechamento e reabertura. Alíquotas efetivas do Simples Nacional. |
| `taxauthority` | Extrato da **apuração assistida** da Receita, conferência nota a nota e DARF. |
| `platform` | Módulo aberto: tenant (`ScopedValue`), segurança, Problem Details, Kafka, fila de trabalho, idempotência, histórico, armazenamento de objetos (S3/R2). |

As fronteiras são verificadas em teste (`ModularityTest`): acessar o `internal` de outro módulo
ou criar dependência cíclica quebra o build.

## Decisões que valem a conversa

- **Isolamento entre escritórios no banco, não no código** ([ADR 0002](docs/adr/0002-multi-tenant-com-rls.md)).
  Row Level Security do PostgreSQL em todas as tabelas multi-tenant, *fail closed*. Os repositórios
  não têm `WHERE tenant_id`, e mesmo assim um escritório não enxerga o outro.
- **Permissão por usuário, também no banco** ([ADR 0008](docs/adr/0008-permissao-por-usuario.md)).
  Cada escritório define as funções da equipe e as empresas de cada pessoa. O RLS esconde as outras
  empresas e recusa a escrita fora da área.
- **Escrituração imutável garantida pelo PostgreSQL.** O usuário da aplicação não tem `UPDATE`/`DELETE`
  em lançamentos, e uma *constraint trigger* adiada recusa no `COMMIT` qualquer lançamento com
  débito ≠ crédito, mesmo que inserido por fora da aplicação. Correção só por estorno.
- **Calculadora oficial como serviço, não reimplementada** ([ADR 0003](docs/adr/0003-calculadora-da-receita-como-servico.md)).
  A imagem é compilada da tag da Receita, a chamada fica fora da transação do banco e o cliente
  usa `@Retryable` e `@ConcurrencyLimit` nativos do Spring Framework 7.
- **Outbox + consumidores idempotentes** ([ADR 0004](docs/adr/0004-outbox-e-idempotencia.md)).
  O documento e o evento são gravados na mesma transação, e a reentrega não duplica lançamento
  (`UNIQUE` na origem). Nas telas, reenviar o formulário também não duplica nota (`Idempotency-Key`).
- **Resposta perdida não vira nota em dobro** ([ADR 0006](docs/adr/0006-emissao-de-nfe.md)). A nota é
  gravada como "aguardando" antes do envio. Se a SEFAZ ou o sistema nacional não respondem, uma fila
  pergunta pela chave até saber. Nota autorizada não volta atrás: quem garante é o banco.
- **Java 25 de verdade:** `ScopedValue` para o tenant (sem `ThreadLocal` vazando entre requisições),
  virtual threads, records em toda a borda.
- **Imagens no Cloudflare R2, nunca no banco** ([ADR 0005](docs/adr/0005-imagens-no-cloudflare-r2.md)).
  Bucket privado com URL assinada de 10 minutos (ou CDN, se houver domínio). Tipo detectado pelos
  bytes, não pela extensão (SVG recusado por risco de XSS). Chaves separadas por escritório.
  MinIO faz o papel do R2 no compose e nos testes, e o bucket de produção sai do Terraform.
- **Emissão com a biblioteca padrão do Java** ([ADR 0006](docs/adr/0006-emissao-de-nfe.md) e
  [ADR 0007](docs/adr/0007-nfse-nacional-e-receita.md)). XML, XMLDSig e validação contra os **XSD oficiais**
  sem biblioteca de terceiros. SEFAZ, emissor nacional e Receita são portas com dois adaptadores: o de
  verdade e um simulado, que confere schema, assinatura e regras com os códigos oficiais.
- **Crédito só depois de confirmado.** A compra nasce com o crédito pendente. Ele entra na apuração quando
  a Receita o libera no extrato ou quando o contador confirma que o tributo foi pago.
- **Monolito modular** ([ADR 0001](docs/adr/0001-monolito-modular.md)): consistência de um banco só,
  com eventos já externalizados para Kafka caso um módulo precise virar serviço.

## Como rodar

### Testes
| Camada | Comando | O que roda de verdade |
|---|---|---|
| Unidade | `cd apps/api && ./mvnw test` | Regras puras: partidas dobradas, apuração, CNPJ, XML da NF-e e da NFS-e contra os XSD oficiais, assinatura, PDFs, clientes SOAP e REST contra um servidor local |
| Integração | `cd apps/api && ./mvnw verify` | Spring + PostgreSQL + Kafka (Testcontainers). SEFAZ, emissor nacional e Receita caem, recusam e perdem respostas de propósito |
| Web | `pnpm --filter web test` | Textos, formatos, sessão, conversão de formulário (Vitest) |
| Ponta a ponta da API | `docker compose up -d --build --wait razao`<br>`cd apps/api && ./mvnw -Pe2e verify` | O sistema no ar, testado só por HTTP. Calculadora **real** da Receita, login **real** no Keycloak, Postgres e Kafka |
| Navegador | `RAZAO_CLOCK_OFFSET=P120D docker compose --profile web up -d --build --wait web`<br>`pnpm --filter web e2e` | Playwright no sistema inteiro: emissão, importação, conferência, fechamento, e cada tela nos dois temas, no computador e no celular, com axe |

O e2e da API confere os tributos contra o exemplo da documentação da própria calculadora (curso de
R$ 1.200 com redução de 60% → CBS R$ 42,24). `RAZAO_CLOCK_OFFSET=P120D` adianta o relógio: a cobrança da
CBS só começa em 01/03/2027, e antes disso os valores são informativos. O CI (`.github/workflows/ci.yml`) roda tudo isso.

### Docker Compose
```bash
docker compose --profile web up -d --build --wait web    # tudo, com as telas em http://localhost:3000
docker compose up -d --build --wait razao                # só a API, para rodar o front com pnpm dev
```
- API: http://localhost:8080/swagger-ui.html
- Calculadora da Receita: http://localhost:8081/api/swagger-ui.html
- Keycloak: http://localhost:8180 (admin/admin). Usuários (senha `razao`): `admin.tatui`, `contador.tatui`, `auditor.tatui`, `atendente.tatui`, `admin.curitiba`, `contador.curitiba`. **Só os `admin.*` entram vendo tudo**: os demais esperam ser liberados na tela Equipe, depois do primeiro login. Se o Keycloak já existia, recrie o contêiner para importar os usuários novos: `docker compose up -d --force-recreate keycloak`
- Grafana com os traces, se ligar: `RAZAO_TRACING_SAMPLING=1 docker compose --profile observability up -d` → http://localhost:3001
- MinIO, no lugar do R2: http://localhost:9001 (razao / razao-secret)
- PostgreSQL: `localhost:5433`, para não disputar a 5432 com um Postgres já instalado. `RAZAO_DB_PORT` troca a porta.

Depois é só seguir [`apps/api/http/razao.http`](apps/api/http/razao.http) (IntelliJ ou VS Code REST Client).

### Frontend (apps/web)
Com o compose no ar (API e Keycloak):
```bash
pnpm install
cp apps/web/.env.example apps/web/.env.local   # e gere o AUTH_SECRET: npx auth secret
pnpm dev                                        # http://localhost:3000
```
Entre com `admin.tatui` / `razao` e libere os demais em Equipe. O cliente `razao-web` já vem no realm do Keycloak.
As telas estão em [`apps/web/README.md`](apps/web/README.md).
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

## Ligar a emissão de verdade

Cada empresa escolhe, na aba Emissão, entre teste e produção, e envia o próprio certificado A1. O que
liga a comunicação é a configuração da API:

| Variável | Helm | O que faz |
|---|---|---|
| `RAZAO_NFE_AUTHORIZER=sefaz` | `nfe.authorizer` | NF-e pela SEFAZ do estado de cada empresa |
| `RAZAO_NFSE_AUTHORIZER=sefin` | `nfse.authorizer` | NFS-e pelo sistema nacional (só município que aderiu ao emissor nacional) |
| `RAZAO_TAX_AUTHORITY_MODE=live` | `taxAuthority.mode` | Extrato da CBS e DARF na Receita, com a credencial que cada empresa gera no portal |
| `RAZAO_SECRETS_KEY` | `secretsKey.secret` | Chave que cifra certificado e credencial. Guarde fora do cluster: sem ela, eles não abrem |
| `RAZAO_NFE_CONTACT_*` | `nfe.technicalContact` | Responsável técnico, que alguns estados exigem no XML |

Comece em teste (homologação), com um certificado válido, antes de emitir a primeira nota em produção.

## API

O contrato inteiro está em [`docs/openapi.json`](docs/openapi.json) e no Swagger. O que cada pessoa pode vem da função dela no escritório
e das empresas liberadas ([ADR 0008](docs/adr/0008-permissao-por-usuario.md)).

| Recurso | Rotas (as que começam com `…` ficam em `/api/companies/{id}`) |
|---|---|
| Empresas | `/api/companies`, `…/logo`, `…/certificate`, `…/audit`, `/api/cities` |
| Documentos | `…/documents`, `…/documents/import`, `/api/documents/{id}` (`/xml`, `/cancellation`, `/credit-confirmation`) |
| Créditos | `…/pending-credits`, `…/credit-confirmations` |
| NF-e | `/api/invoice-profiles`, `…/invoice-settings`, `…/invoices`, `…/invoices/preview`, `…/sefaz-status`, `/api/invoices/{id}` (`/xml`, `/danfe`, `/cancellation`, `/corrections`) |
| NFS-e | `/api/service-catalog`, `/api/service-profiles`, `…/service-settings`, `…/service-invoices`, `…/service-invoices/preview`, `/api/service-invoices/{id}` (`/xml`, `/danfse`, `/cancellation`) |
| Contabilidade | `/api/chart-of-accounts`, `…/journal-entries`, `…/trial-balance`, `/api/journal-entries/{id}/reversal` |
| Apuração | `…/tax-periods/{AAAA-MM}`, `/close`, `/reopen`, `…/simplified-rates` |
| Receita | `…/authority-credential`, `…/authority-requests`, `…/authority-comparison` |
| Equipe | `/api/me`, `/api/team/members`, `/api/team/roles` (as duas últimas, só administrador) |
| Erros | `/api/error-codes` (público) |

Erros seguem a RFC 9457 (Problem Details), sempre com um `code` estável (`EMP-001`, `FIS-002`,
`CTB-002`...) e mensagem traduzida pelo `Accept-Language` (**pt-BR**, **en**, **es**), inclusive
nos 401/403 da camada de segurança e nas mensagens do Bean Validation. Catálogo completo em
[`docs/erros.md`](docs/erros.md) e em `GET /api/error-codes`. Rejeições da calculadora da Receita
voltam como `FIS-002`, com os erros por item em `details`.

## Limitações conhecidas

- **Ainda não emitiu em ambiente oficial.** Os clientes da SEFAZ, do emissor nacional e da Receita foram
  testados contra servidores que imitam a documentação oficial. Falta o ensaio em homologação, que exige
  certificado A1 e credencial de uma empresa real.
- O plano de contas e as regras de contabilização são **didáticos**. Um contador precisa validar o
  mapeamento, e um tributarista, a regra do crédito (art. 48 da LC 214/2025).
- As alíquotas internas de ICMS por estado, usadas no DIFAL, vêm de tabelas privadas. Confira as do seu estado.
- NF-e fora do que o sistema faz: ICMS-ST, IPI, Imposto Seletivo no XML, devolução, contingência, NFC-e.
- NFS-e fora do que o sistema faz: município sem o emissor nacional, exportação, obra, evento, imóvel e substituição.
- A alíquota do ISS que vale é a que o município informou ao sistema nacional; a do cadastro é previsão.
  Quando a nota sai com outro valor, a tela avisa. O simulador responde sempre com 5%.
- Simples Nacional: o contador informa a alíquota efetiva do mês. O sistema não calcula faixa nem sublimite, e
  não atende quem opta por recolher CBS e IBS pelo regime regular.
- Backup configurado no chart, mas a restauração ainda não foi ensaiada ([`docs/backup.md`](docs/backup.md)).

## Créditos

A Calculadora de Tributos é da Secretaria Especial da Receita Federal do Brasil, licença MIT:
[ReceitaFederal/calculadora-rtc-regime-regular](https://github.com/ReceitaFederal/calculadora-rtc-regime-regular).
Este repositório não copia o código dela: a imagem é compilada a partir da tag oficial.

Os XSD da NFS-e (`apps/api/src/main/resources/nfse/schemas`), a lista nacional de serviços e o logo da NFS-e são
os publicados em [gov.br/nfse](https://www.gov.br/nfse/pt-br/biblioteca/documentacao-tecnica/documentacao-atual).

Os XSD da NF-e (`apps/api/src/main/resources/nfe/schemas`) são os publicados no Portal Nacional da NF-e,
na versão com os grupos da reforma tributária, obtidos de [Samuel-Oliveira/Java_NFe](https://github.com/Samuel-Oliveira/Java_NFe) (MIT).
