# Razão · web

Frontend do escritório contábil em **Next.js 16** (App Router, Cache Components, Server Actions),
**React 19**, **Tailwind CSS 4** e **Auth.js** com Keycloak.

## Como funciona

- **BFF.** O navegador nunca chama a API Java. Server Components e Server Actions chamam a API no
  servidor com o access token do usuário (`src/lib/api/client.ts`). O token fica no cookie
  criptografado do Auth.js, e `/api/auth/session` devolve a sessão **sem** ele.
- **Cliente tipado.** `openapi-fetch` + tipos gerados de [`docs/openapi.json`](../../docs/openapi.json)
  (`pnpm api:gen`). Mudou o contrato da API, o TypeScript acusa onde o front quebrou.
- **Erros da API.** Problem Details com código estável (`EMI-004`, `GER-001`…). As Server Actions
  devolvem código, mensagem (já em pt-BR, pela API) e erros por campo para o formulário.
- **Autorização é da API.** O `proxy.ts` só redireciona quem não está logado; a função e as permissões
  vêm de `GET /api/me` e servem para não oferecer o que a API recusaria. Um 403 numa página leva a
  `/sem-acesso`.
- **Nada de cache de dados no servidor.** Dados contábeis são por escritório e mudam a cada
  emissão; as telas leem na hora, atrás de `<Suspense>`, e o shell estático é pré-renderizado.

## Telas

| Rota | O que faz |
|---|---|
| `/empresas` | Lista e cadastro de empresas |
| `/empresas/[id]/cadastro` | Dados da empresa e regime |
| `/empresas/[id]/simples` | Alíquotas efetivas do mês, para empresa do Simples Nacional |
| `/empresas/[id]/emissao` | Certificado A1, dados de NF-e, logo e dados de NFS-e |
| `/empresas/[id]/notas`, `/nova`, `/[invoiceId]` | NF-e: lista do mês, emissão com prévia dos tributos, detalhe, PDF, XML, carta de correção e cancelamento |
| `/empresas/[id]/notas/servicos`, `/nova`, `/[invoiceId]` | NFS-e: lista do mês, emissão com prévia e retenções, detalhe, PDF, XML e cancelamento |
| `/empresas/[id]/documentos`, `/novo`, `/importar`, `/[documentId]` | Documentos do mês, registro à mão, importação de XML e memória de cálculo da Receita |
| `/empresas/[id]/creditos` | Compras com crédito esperando confirmação |
| `/empresas/[id]/apuracao` | CBS e IBS do mês, fechamento e reabertura |
| `/empresas/[id]/receita` | Credencial, extrato da apuração assistida, conferência nota a nota e DARF |
| `/empresas/[id]/lancamentos`, `/novo` | Lançamentos do período, lançamento manual e estorno |
| `/empresas/[id]/balancete` | Balancete do período |
| `/empresas/[id]/historico` | Quem mudou o quê |
| `/perfis`, `/servicos` | O que o escritório cadastra uma vez: perfis de emissão da NF-e e serviços da NFS-e |
| `/erros` | Catálogo de códigos de erro da API |

As listas abrem em grade ou em cards. A escolha fica no cookie `razao-list-view`, e as duas visões saem das mesmas colunas, declaradas com `RecordList` (`src/components/record-list.tsx`).

As rotas e os textos são em português, porque quem usa os lê. Componentes, campos e funções são em inglês.

## Formulários

Use `<Form action={…}>` (ou `submitKeepingValues`, quando há mais de um botão de envio) no lugar de
`<form action={…}>`. O React limpa os campos quando a action termina, mesmo que ela devolva erro, e o
contador perderia o que digitou. Números digitados passam por `parseDecimal`: em pt-BR, `1.200` é mil e duzentos.

## Temas

Claro e escuro, com o do sistema como padrão. As cores são papéis (`surface`, `ink`, `link`…) definidos em
`src/app/globals.css` com um valor para cada tema; nas telas, use os papéis e nunca uma cor fixa. As regras
estão em [`DESIGN.md`](DESIGN.md).

## Rodando

```bash
pnpm install                       # na raiz do repositório
cp apps/web/.env.example apps/web/.env.local
pnpm dev                           # http://localhost:3000
```

Precisa da API (8080) e do Keycloak (8180) no ar: `docker compose up -d razao` na raiz.

```bash
pnpm --filter web typecheck
pnpm --filter web lint
pnpm --filter web test
pnpm --filter web build
```

O teste de navegador precisa do sistema inteiro no ar, com o relógio adiantado:

```bash
RAZAO_CLOCK_OFFSET=P120D docker compose --profile web up -d --build --wait web
pnpm --filter web exec playwright install chromium    # só na primeira vez
pnpm --filter web e2e
```
