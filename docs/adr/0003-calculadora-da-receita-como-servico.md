# ADR 0003: Calculadora de Tributos da Receita como serviço interno separado

**Status:** aceito

## Contexto
Em novembro de 2026 a Receita Federal publicou no GitHub, sob licença MIT, o código da
Calculadora de Tributos da Reforma Tributária (CBS, IBS e IS), com memória de cálculo e
fundamentação legal. É uma API Spring Boot 4 / Java 25 com banco SQLite embarcado, e as regras
normativas são atualizadas pela própria Receita.

Opções: (a) reimplementar as regras; (b) copiar o código para dentro do projeto;
(c) rodar a calculadora como serviço, na versão oficial.

## Decisão
(c). A imagem é compilada a partir da tag oficial (`calculadora/Dockerfile`, versão fixada em
`CALCULADORA_VERSAO`) e roda como Deployment próprio no Kubernetes, acessível só pela API do
Razão (NetworkPolicy, porque a calculadora não tem autenticação).

O cliente é uma HTTP Interface do Spring (`CalculadoraTributosApi`) com:
- `@Retryable` nativo do Spring Framework 7 (só falha de rede e 5xx, backoff exponencial com jitter);
- `@ConcurrencyLimit` como bulkhead;
- timeouts explícitos de conexão e leitura;
- chamada **fora** da transação do banco, para uma calculadora lenta não prender conexão do pool.

## Consequências
- Atualizar as regras da Reforma é trocar a tag da imagem; o resultado é o mesmo da Receita.
- Deployment separado em vez de sidecar: ela mantém ~100 MB de cache em memória, e poucas
  réplicas compartilhadas custam menos que uma cópia por pod da API.
- O payload segue o leiaute da NF-e (`IBSCBS`, `gIBSCBS`...). O `MapeadorResultado` isola isso
  do domínio e é testado contra uma resposta real tirada do repositório da Receita.
