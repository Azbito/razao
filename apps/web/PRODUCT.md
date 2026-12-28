# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users
Contadores e auxiliares de escritórios de contabilidade que atendem várias empresas-clientes e,
no dia a dia, importam notas de compra, emitem NF-e e NFS-e, conferem lançamentos e fecham a apuração mensal.
Auditores do escritório consultam tudo sem alterar nada. Por ser também projeto de portfólio, a
tela de login é vista por recrutadores e avaliadores técnicos: ela precisa parecer produto real
e, ao mesmo tempo, oferecer acesso de demonstração de forma discreta.

## Product Purpose
Levar o escritório do documento fiscal à apuração de CBS e IBS sem retrabalho: cada nota passa
pela calculadora oficial da Receita, vira lançamento contábil por partidas dobradas e alimenta a
apuração do mês. Sucesso é o contador emitir uma nota informando só o cliente e o que foi vendido e ver a
contabilidade e a apuração já atualizadas.

## Positioning
Usa a Calculadora de Tributos oficial da Receita Federal (código aberto) como fonte do cálculo
de CBS/IBS/IS, em vez de reimplementar a regra. Escrituração imutável garantida no banco e
isolamento por escritório com Row Level Security no PostgreSQL.

## Operating Context
Multi-tenant: cada escritório só enxerga as próprias empresas. Cada pessoa tem uma função definida pelo escritório
(administrador, contador, auxiliar, atendente, auditor ou outra), com consulta ou alteração por área, e
as empresas que atende; o administrador libera na tela Equipe. Login único (SSO) pelo Keycloak do escritório, padrão OIDC; a tela do Razão é a
porta de entrada e o botão leva ao Keycloak. Trabalho por competência mensal (AAAA-MM).

## Capabilities and Constraints
- Empresas (CNPJ inclusive alfanumérico, matriz e filiais, regime regular ou Simples), documentos digitados
  ou importados do XML, emissão e cancelamento de NF-e e de NFS-e nacional, com PDF, crédito que só conta
  depois de confirmado, lançamentos, estorno, balancete, apuração com fechamento, conferência com a apuração
  assistida da Receita, DARF e histórico de quem mudou o quê.
- Login: manter o SSO do Keycloak (decidido). Nada de formulário de senha no próprio app.
- A comunicação com SEFAZ, sistema nacional da NFS-e e Receita está pronta e vem desligada: de fábrica, os três
  são simulados. Ainda não houve ensaio em ambiente oficial; não alegar que já emite em produção.
- Idioma da interface: português do Brasil.

## Brand Commitments
Nome: Razão (o livro-razão da contabilidade).

## Evidence on Hand
- Exemplo oficial da documentação da calculadora, conferido nos testes e2e: curso de R$ 1.200,00
  com redução de 60% → CBS R$ 42,24, IBS UF R$ 0,24, IBS municipal R$ 0,24.
- Usuários de demonstração do ambiente local: `admin.tatui`, `contador.tatui`,
  `auditor.tatui`, `atendente.tatui`, `contador.curitiba`, senha `razao`.
- Não há clientes, depoimentos, métricas de uso nem logos de parceiros. Não inventar.

## Product Principles
1. O cálculo oficial é a fonte da verdade; a interface mostra de onde veio cada número.
2. O contador informa o que muda; o resto vem da configuração do escritório.
3. Nada se apaga na contabilidade: correção é estorno, e a interface trata isso como normal.
4. O isolamento entre escritórios é garantido pelo banco, não pela tela.
