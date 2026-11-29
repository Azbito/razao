# Códigos de erro

Toda resposta de erro da API segue a RFC 9457 (Problem Details) e traz um `code` estável.
Trate o **código**, não o texto: o texto muda com o idioma (`Accept-Language`: pt-BR, en, es).

```json
{
  "type": "https://razao.azbito.dev/erros/CTB-002",
  "title": "Business rule violated",
  "status": 422,
  "detail": "Entries do not balance: debits 100.00, credits 90.00.",
  "instance": "/api/companies/7f3c.../journal-entries",
  "code": "CTB-002"
}
```

- `errors`: em `GER-001`, a lista de campos inválidos (`field`, `message`).
- `details`: em `FIS-002`, os erros por item devolvidos pela calculadora da Receita (vêm em português, direto da Receita); em `EMI-004`, o `status` (cStat) e o `motivo` da rejeição da SEFAZ.
- O catálogo também está na API: `GET /api/error-codes` (público, no idioma do `Accept-Language`).
- Código publicado nunca muda de significado. Erro novo ganha código novo.

> Gerado a partir de `CodigoErro.java` e `i18n/mensagens*.properties`.


## Geral

| Código | HTTP | Mensagem (pt-BR) | Message (en) |
|---|---|---|---|
| `GER-001` | 400 | Um ou mais campos são inválidos. Veja a lista em errors. | One or more fields are invalid. See the list in errors. |
| `GER-002` | 409 | Registro duplicado ou referência inválida. | Duplicate record or invalid reference. |
| `GER-003` | 400 | O corpo da requisição não pôde ser lido. Verifique o JSON. | The request body could not be read. Check the JSON. |
| `GER-004` | 413 | Arquivo maior que o limite permitido. | File is larger than the allowed limit. |
| `GER-005` | 405 | Método HTTP não suportado nesta rota. | HTTP method not supported on this route. |
| `GER-006` | 415 | Tipo de conteúdo não suportado. | Unsupported content type. |
| `GER-007` | 404 | Rota não encontrada. | Route not found. |
| `GER-008` | 400 | Parâmetro ausente ou com formato inválido. | Missing parameter or invalid format. |
| `GER-999` | 500 | Erro interno inesperado. Tente novamente mais tarde. | Unexpected internal error. Please try again later. |

## Autenticação

| Código | HTTP | Mensagem (pt-BR) | Message (en) |
|---|---|---|---|
| `AUT-001` | 401 | Autenticação necessária. Envie um token Bearer válido. | Authentication required. Send a valid Bearer token. |
| `AUT-002` | 403 | Seu perfil não tem permissão para esta operação. | Your role is not allowed to perform this operation. |
| `AUT-003` | 403 | O token não informa um escritório válido. | The token does not carry a valid accounting firm. |

## Empresas

| Código | HTTP | Mensagem (pt-BR) | Message (en) |
|---|---|---|---|
| `EMP-001` | 404 | Empresa {0} não encontrada. | Company {0} not found. |
| `EMP-002` | 422 | CNPJ inválido: {0}. | Invalid CNPJ: {0}. |
| `EMP-003` | 422 | Já existe uma empresa com o CNPJ {0} neste escritório. | A company with CNPJ {0} already exists in this accounting firm. |
| `EMP-004` | 404 | A empresa {0} não tem logo. | Company {0} has no logo. |
| `EMP-005` | 422 | O arquivo enviado está vazio. | The uploaded file is empty. |
| `EMP-006` | 422 | O logo deve ter no máximo {0} MB. | The logo must be at most {0} MB. |
| `EMP-007` | 422 | Formato não aceito. Envie PNG, JPEG ou WebP. | Format not accepted. Upload PNG, JPEG or WebP. |
| `EMP-008` | 400 | Não foi possível ler o arquivo enviado. | The uploaded file could not be read. |

## Fiscal

| Código | HTTP | Mensagem (pt-BR) | Message (en) |
|---|---|---|---|
| `FIS-001` | 404 | Documento fiscal {0} não encontrado. | Tax document {0} not found. |
| `FIS-002` | 422 | A Calculadora de Tributos da Receita Federal rejeitou a operação: {0} | The Brazilian Federal Revenue tax calculator rejected the operation: {0} |
| `FIS-003` | 503 | A Calculadora de Tributos está indisponível. Tente novamente em instantes. | The tax calculator is unavailable. Please try again shortly. |
| `FIS-004` | 422 | A NF-e com chave {0} já foi registrada para esta empresa. | The NF-e with access key {0} has already been registered for this company. |
| `FIS-005` | 422 | Empresas do Simples Nacional ainda não são suportadas. | Simples Nacional companies are not supported yet. |
| `FIS-006` | 502 | A calculadora não devolveu o resultado do item {0}. | The calculator did not return the result for item {0}. |

## Contabilidade

| Código | HTTP | Mensagem (pt-BR) | Message (en) |
|---|---|---|---|
| `CTB-001` | 404 | Lançamento {0} não encontrado. | Journal entry {0} not found. |
| `CTB-002` | 422 | As partidas não fecham: débitos {0}, créditos {1}. | Entries do not balance: debits {0}, credits {1}. |
| `CTB-003` | 422 | O lançamento precisa de pelo menos duas partidas com valor. | A journal entry needs at least two lines with an amount. |
| `CTB-004` | 422 | O valor de uma partida não pode ser negativo. | A line amount cannot be negative. |
| `CTB-005` | 422 | O lançamento precisa de ao menos um débito e um crédito. | A journal entry needs at least one debit and one credit. |
| `CTB-006` | 422 | Não é possível estornar um estorno. | A reversal cannot be reversed. |
| `CTB-007` | 422 | O lançamento {0} já foi estornado. | Journal entry {0} has already been reversed. |
| `CTB-008` | 422 | A conta {0} é sintética e não recebe lançamentos. | Account {0} is a summary account and cannot receive entries. |
| `CTB-009` | 422 | Contas inexistentes no plano de contas: {0}. | Accounts not found in the chart of accounts: {0}. |

## Apuração

| Código | HTTP | Mensagem (pt-BR) | Message (en) |
|---|---|---|---|
| `APU-001` | 404 | Apuração da empresa {0} na competência {1} não encontrada. | Tax period {1} not found for company {0}. |
| `APU-002` | 422 | A competência {0} já está fechada. | Tax period {0} is already closed. |
| `APU-003` | 422 | Feche antes a competência {0}. | Close tax period {0} first. |

## Armazenamento de imagens

| Código | HTTP | Mensagem (pt-BR) | Message (en) |
|---|---|---|---|
| `ARM-001` | 503 | O armazenamento de imagens está indisponível. Tente novamente em instantes. | Image storage is unavailable. Please try again shortly. |

## Emissão de NF-e

| Código | HTTP | Mensagem (pt-BR) | Message (en) |
|---|---|---|---|
| `EMI-001` | 404 | Perfil de emissão {0} não encontrado. | Invoice profile {0} not found. |
| `EMI-002` | 422 | A empresa {0} não tem configuração de emissão. Cadastre em /invoice-settings antes de emitir. | Company {0} has no invoice settings. Set them up at /invoice-settings before issuing. |
| `EMI-003` | 422 | Nenhum perfil de emissão aplicável: informe perfilId, defina o perfil da empresa ou marque um perfil como padrão do escritório. | No invoice profile applies: send perfilId, set the company profile or mark a profile as the firm default. |
| `EMI-004` | 422 | NF-e rejeitada pela SEFAZ: {0} - {1} | NF-e rejected by SEFAZ: {0} - {1} |
| `EMI-005` | 404 | Nota fiscal {0} não encontrada. | Invoice {0} not found. |
| `EMI-006` | 422 | CPF/CNPJ do destinatário inválido: {0}. | Invalid customer CPF/CNPJ: {0}. |
| `EMI-007` | 503 | A SEFAZ está indisponível. Nenhum número foi consumido; tente novamente em instantes. | SEFAZ is unavailable. No invoice number was used; please try again shortly. |
| `EMI-008` | 409 | O perfil {0} é usado por {1} empresa(s) e não pode ser removido. | Profile {0} is used by {1} company(ies) and cannot be deleted. |
| `EMI-009` | 422 | O número {0} da série {1} já foi usado (última nota emitida: {2}). | Number {0} of series {1} has already been used (last issued invoice: {2}). |
| `EMI-010` | 404 | A empresa {0} não tem configuração de emissão. | Company {0} has no invoice settings. |
