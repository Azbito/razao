# ADR 0001: Monolito modular com Spring Modulith, não microsserviços

**Status:** aceito

## Contexto
O domínio tem áreas com regras próprias: empresas, fiscal (documentos + calculadora), emissão de notas,
contabilidade (partidas dobradas), apuração (CBS/IBS) e a conversa com a Receita. Elas precisam de consistência forte
em alguns pontos (documento gravado ⇔ evento publicado) e o time é pequeno.

## Decisão
Um único deployable, com módulos verificados em teste (`ModularityTest`):
- cada módulo expõe só o pacote raiz; `internal` é privado;
- comunicação entre módulos por eventos de domínio (`TaxDocumentRegistered`, `TaxPeriodClosed`)
  ou por interfaces públicas pequenas (`CompanyDirectory`);
- dependência cíclica ou acesso a `internal` de outro módulo quebra o build.

## Consequências
- Uma transação, um banco, um deploy: sem saga distribuída para manter documento e evento consistentes.
- Fronteiras explícitas: extrair um módulo para um serviço depois é trocar o listener local por um
  consumidor Kafka, porque os eventos já são externalizados com o mesmo payload.
- A calculadora da Receita é a exceção e roda separada (ADR 0003), porque já é um serviço pronto
  e com ciclo de vida próprio.
