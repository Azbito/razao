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
- **Autorização é da API.** O `proxy.ts` só redireciona quem não está logado; papéis (CONTADOR/AUDITOR)
  e isolamento por escritório (RLS) são garantidos no backend. A interface só esconde o que o
  auditor não pode fazer.
- **Nada de cache de dados no servidor.** Dados contábeis são por escritório e mudam a cada
  emissão; as telas leem na hora, atrás de `<Suspense>`, e o shell estático é pré-renderizado.

## Telas

| Rota | O que faz |
|---|---|
| `/empresas` | Lista e cadastro de empresas |
| `/empresas/[id]/emissao` | IE, endereço, série, numeração, ambiente e perfil da empresa |
| `/empresas/[id]/notas` | NF-e emitidas na competência, download do XML autorizado |
| `/empresas/[id]/notas/nova` | Emissão: destinatário + itens, prévia de ICMS/PIS/COFINS/CBS/IBS e envio |
| `/empresas/[id]/documentos`, `lancamentos`, `balancete`, `apuracao` | Escrituração e apuração de CBS/IBS |
| `/perfis` | Perfis de emissão do escritório |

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
pnpm --filter web build
```
