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
- `details`: em `FIS-002`, os erros por item devolvidos pela calculadora da Receita, em português; em `EMI-004` e `NFS-005`, o `status` e o `reason` da recusa, com o `invoiceId` da nota recusada.
- O catálogo também está na API: `GET /api/error-codes` (público, no idioma do `Accept-Language`).
- Código publicado nunca muda de significado. Erro novo ganha código novo.

> As tabelas saem de `ErrorCode.java` e `i18n/messages*.properties`. Um teste recusa o build se elas ficarem para trás.

<!-- gerado por MessagesTest a partir daqui -->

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
| `GER-009` | 400 | O cabeçalho Idempotency-Key deve ter de 16 a 80 letras, números, hífen ou sublinhado. | The Idempotency-Key header must have 16 to 80 letters, digits, hyphens or underscores. |
| `GER-010` | 422 | Este envio já foi usado com outros dados. Abra o formulário de novo e reenvie. | This submission was already used with different data. Reopen the form and send it again. |
| `GER-011` | 409 | Este envio ainda está sendo processado. Espere alguns segundos e atualize a página. | This submission is still being processed. Wait a few seconds and refresh the page. |
| `GER-999` | 500 | Erro interno inesperado. Tente novamente mais tarde. | Unexpected internal error. Please try again later. |

## Autenticação

| Código | HTTP | Mensagem (pt-BR) | Message (en) |
|---|---|---|---|
| `AUT-001` | 401 | Autenticação necessária. Envie um token Bearer válido. | Authentication required. Send a valid Bearer token. |
| `AUT-002` | 403 | Seu perfil não tem permissão para esta operação. | Your role is not allowed to perform this operation. |
| `AUT-003` | 403 | O token não informa um escritório válido. | The token does not carry a valid accounting firm. |
| `AUT-004` | 403 | Você ainda não tem função neste escritório. Peça a liberação ao administrador. | You do not have a role in this firm yet. Ask the administrator to grant access. |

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
| `EMP-009` | 422 | O município {0} não existe em {1}. Confira o código do IBGE. | City {0} does not exist in {1}. Check the IBGE code. |
| `EMP-010` | 422 | UF inexistente: {0}. | Unknown state: {0}. |
| `EMP-011` | 422 | A empresa {0}, da mesma raiz de CNPJ, está em outro regime. Matriz e filiais têm o mesmo regime. | Company {0}, with the same tax ID root, is under a different regime. Head office and branches share the same regime. |

## Fiscal

| Código | HTTP | Mensagem (pt-BR) | Message (en) |
|---|---|---|---|
| `FIS-001` | 404 | Documento fiscal {0} não encontrado. | Tax document {0} not found. |
| `FIS-002` | 422 | A Calculadora de Tributos da Receita Federal rejeitou a operação: {0} | The Brazilian Federal Revenue tax calculator rejected the operation: {0} |
| `FIS-003` | 503 | A Calculadora de Tributos está indisponível. Tente novamente em instantes. | The tax calculator is unavailable. Please try again shortly. |
| `FIS-004` | 422 | A NF-e com chave {0} já foi registrada para esta empresa. | The NF-e with access key {0} has already been registered for this company. |
| `FIS-005` | 422 | Empresas do Simples Nacional ainda não são suportadas. | Companies under Simples Nacional are not supported yet. |
| `FIS-006` | 502 | A calculadora não devolveu o resultado do item {0}. | The calculator did not return the result for item {0}. |
| `FIS-007` | 422 | A chave de acesso {0} é inválida. Confira se todos os números foram copiados. | Access key {0} is invalid. Check that every digit was copied. |
| `FIS-008` | 422 | A chave de acesso é de outra nota: {0}. Confira os dados ou a chave. | The access key belongs to another invoice: {0}. Check the data or the key. |
| `FIS-009` | 422 | A data de emissão {0} ainda não chegou. | The issue date {0} is in the future. |
| `FIS-010` | 422 | Ainda não há alíquota de {0} cadastrada para {1}. | There is no {0} rate registered for {1} yet. |
| `FIS-011` | 422 | Informe o fornecedor da compra: CNPJ ou CPF, ou a chave de acesso da nota. | Enter the supplier: tax ID, or the access key of the invoice. |
| `FIS-012` | 422 | O documento {0} já está registrado nesta empresa. Se o anterior estiver errado, cancele-o antes. | Document {0} is already registered for this company. If the previous one is wrong, cancel it first. |
| `FIS-013` | 422 | O documento {0} já foi cancelado. | Document {0} has already been cancelled. |
| `FIS-014` | 422 | Esta nota foi emitida aqui. Cancele pela tela da nota, que cancela também na SEFAZ ou no sistema nacional da NFS-e. | This invoice was issued here. Cancel it on the invoice page, which also cancels it at SEFAZ or in the national NFS-e system. |
| `FIS-015` | 422 | O documento {0} não tem crédito aguardando confirmação. | Document {0} has no credit awaiting confirmation. |
| `FIS-016` | 422 | O crédito da nota {0} não pode entrar em {1}: a compra é de {2}. | The credit of invoice {0} cannot be used in {1}: the purchase is from {2}. |
| `FIS-017` | 422 | No item {0}, ICMS, ISS, PIS e COFINS somam mais que o valor do item. | On item {0}, ICMS, ISS, PIS and COFINS add up to more than the item amount. |
| `FIS-018` | 422 | CPF ou CNPJ inválido: {0}. | Invalid CPF or CNPJ: {0}. |
| `FIS-019` | 422 | Falta a alíquota efetiva do Simples para a atividade {0} em {1}. Cadastre em Simples Nacional, na empresa. | The Simples effective rate for activity {0} in {1} is missing. Add it under Simples Nacional, in the company. |
| `FIS-020` | 422 | Esta empresa é do regime regular. Alíquota efetiva só existe no Simples Nacional. | This company is under the regular regime. Effective rates only exist under Simples Nacional. |
| `FIS-021` | 422 | O arquivo não é o XML de uma NF-e, NFC-e ou NFS-e. Peça ao fornecedor o XML autorizado, não o PDF nem o resumo. | This file is not the XML of an NF-e, NFC-e or NFS-e. Ask the supplier for the authorized XML, not the PDF or the summary. |
| `FIS-022` | 422 | A nota foi emitida em ambiente de teste (homologação) e não tem valor fiscal. | This invoice was issued in the test environment and has no fiscal value. |
| `FIS-023` | 422 | O XML não traz a autorização. Na NF-e, peça o arquivo que termina em -procNFe.xml; na NFS-e, o da nota, não o da DPS. | The XML does not include the authorization. For NF-e, ask for the file ending in -procNFe.xml; for NFS-e, the invoice file, not the DPS. |
| `FIS-024` | 422 | O conteúdo do XML mudou depois da assinatura. Peça o arquivo original ao emitente. | The XML content changed after it was signed. Ask the issuer for the original file. |
| `FIS-025` | 422 | Devolução, ajuste, nota de crédito ou de débito e carta de correção ainda não entram pela importação. | Returns, adjustments, credit or debit notes and correction letters cannot be imported yet. |
| `FIS-026` | 422 | A nota é de {0} para {1}. Nenhum dos dois é o CNPJ desta empresa. | This invoice is from {0} to {1}. Neither is this company. |
| `FIS-027` | 422 | A nota {0} foi cancelada, mas não está registrada nesta empresa. Não há o que cancelar. | Invoice {0} was cancelled but is not registered for this company. There is nothing to cancel. |
| `FIS-028` | 422 | Mande até {0} notas por vez, com até {1} MB no total depois de descompactar. | Send up to {0} invoices at a time, up to {1} MB in total once unzipped. |
| `FIS-029` | 404 | Este documento foi digitado: não há XML guardado. | This document was typed in: there is no stored XML. |
| `FIS-030` | 422 | O serviço não pode ter sido prestado em {0}: a data vale só para NFS-e e vai até o dia da emissão. | The service cannot have been provided on {0}: the date applies only to NFS-e and cannot be after the issue date. |
| `FIS-031` | 422 | As retenções passam do valor da nota. | Withheld amounts exceed the invoice amount. |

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
| `CTB-010` | 422 | Este lançamento foi gerado por: {0}. Cancele o documento e o estorno sai junto. | This entry was generated by: {0}. Cancel the document and the reversal is posted with it. |
| `CTB-011` | 422 | Este lançamento é do fechamento do mês. Reabra o mês e o estorno sai junto. | This entry belongs to the month closing. Reopen the month and the reversal is posted with it. |
| `CTB-012` | 422 | O estorno não pode ter data anterior à do lançamento ({0}). | The reversal date cannot be earlier than the entry date ({0}). |
| `CTB-013` | 422 | Este lançamento é da confirmação de um crédito. Desfaça a confirmação no documento e o estorno sai junto. | This entry belongs to a credit confirmation. Undo the confirmation in the document and the reversal is posted with it. |
| `CTB-014` | 422 | A data {0} ainda não chegou. | The date {0} is in the future. |

## Apuração

| Código | HTTP | Mensagem (pt-BR) | Message (en) |
|---|---|---|---|
| `APU-001` | 404 | Apuração da empresa {0} na competência {1} não encontrada. | Tax period {1} not found for company {0}. |
| `APU-002` | 422 | A competência {0} já está fechada. | Tax period {0} is already closed. |
| `APU-003` | 422 | Feche antes a competência {0}. | Close tax period {0} first. |
| `APU-004` | 422 | O mês {0} está fechado. Reabra o mês para registrar ou cancelar algo nele. | Month {0} is closed. Reopen it to register or cancel anything in it. |
| `APU-005` | 422 | O mês {0} ainda não terminou. O fechamento abre em {1}. | Month {0} has not ended yet. Closing opens on {1}. |
| `APU-006` | 422 | Reabra antes o mês {0}. Os meses reabrem do mais recente para o mais antigo. | Reopen month {0} first. Months are reopened from the most recent to the oldest. |
| `APU-007` | 422 | O mês {0} não está fechado. | Month {0} is not closed. |
| `APU-008` | 422 | {1} nota(s) de {0} ainda espera(m) autorização ou cancelamento. O mês fecha depois da resposta. | {1} invoice(s) from {0} still await authorization or cancellation. The month can be closed after the reply. |
| `APU-009` | 422 | Falta a alíquota efetiva do Simples de {0} para a(s) atividade(s) {1}. Cadastre antes de fechar. | The Simples effective rate of {0} is missing for activity(ies) {1}. Add it before closing. |

## Armazenamento de imagens

| Código | HTTP | Mensagem (pt-BR) | Message (en) |
|---|---|---|---|
| `ARM-001` | 503 | O armazenamento de imagens está indisponível. Tente novamente em instantes. | Image storage is unavailable. Please try again shortly. |

## Emissão de NF-e

| Código | HTTP | Mensagem (pt-BR) | Message (en) |
|---|---|---|---|
| `EMI-001` | 404 | Perfil de emissão {0} não encontrado. | Invoice profile {0} not found. |
| `EMI-002` | 422 | A empresa {0} ainda não tem os dados de emissão (inscrição estadual, endereço e série). Preencha antes de emitir. | Company {0} has no invoicing data yet (state registration, address and series). Fill it in before issuing. |
| `EMI-003` | 422 | Nenhum perfil de emissão aplicável: escolha um perfil, defina o perfil da empresa ou marque um perfil como padrão do escritório. | No invoice profile applies: choose a profile, set the company profile or mark a profile as the firm default. |
| `EMI-004` | 422 | NF-e rejeitada pela SEFAZ: {0} - {1} | NF-e rejected by SEFAZ: {0} - {1} |
| `EMI-005` | 404 | Nota fiscal {0} não encontrada. | Invoice {0} not found. |
| `EMI-006` | 422 | CPF/CNPJ do destinatário inválido: {0}. | Invalid customer CPF/CNPJ: {0}. |
| `EMI-008` | 409 | O perfil {0} é usado por {1} empresa(s) e não pode ser removido. | Profile {0} is used by {1} company(ies) and cannot be deleted. |
| `EMI-009` | 422 | O número {0} da série {1} já foi usado (última nota emitida: {2}). | Number {0} of series {1} has already been used (last issued invoice: {2}). |
| `EMI-010` | 404 | A empresa {0} não tem configuração de emissão. | Company {0} has no invoice settings. |
| `EMI-011` | 422 | A nota não passou na conferência do leiaute oficial: {0} | The invoice failed the official layout check: {0} |
| `EMI-012` | 422 | A nota {0} não está autorizada ou tem um pedido esperando a SEFAZ. Só nota autorizada pode ser cancelada ou corrigida. | Invoice {0} is not authorized or has a request waiting for SEFAZ. Only an authorized invoice can be cancelled or corrected. |
| `EMI-013` | 422 | A SEFAZ recusou o pedido: {0} - {1} | SEFAZ refused the request: {0} - {1} |
| `EMI-014` | 422 | {0} não tem certificado digital. Envie o A1 (.pfx) nas configurações da empresa. | {0} has no digital certificate. Upload the A1 file (.pfx) in the company settings. |
| `EMI-015` | 422 | Não deu para abrir o certificado. Confira a senha e se o arquivo é .pfx ou .p12. | The certificate could not be opened. Check the password and that the file is .pfx or .p12. |
| `EMI-016` | 422 | O certificado é de {0}, e a empresa é {1}. Use o e-CNPJ da própria empresa. | The certificate belongs to {0}, and the company is {1}. Use the e-CNPJ of the company itself. |
| `EMI-017` | 422 | O certificado vale de {0} a {1}. Envie um que esteja valendo. | The certificate is valid from {0} to {1}. Upload one that is currently valid. |
| `EMI-018` | 422 | O perfil {0} não serve para o regime desta empresa. No Simples use CSOSN e PIS e COFINS sem alíquota; no regime regular, CST. | Profile {0} does not fit the regime of this company. Under Simples use CSOSN and no PIS or COFINS rate; under the regular regime, CST. |
| `EMI-019` | 422 | O item {0} ficou com valor zero. Confira a quantidade e o valor unitário. | Item {0} has a zero amount. Check the quantity and the unit price. |
| `EMI-020` | 422 | Já existe uma venda registrada com o número {0} da série {1}. Mude o próximo número nas configurações de emissão. | A sale is already registered with number {0} of series {1}. Change the next number in the invoice settings. |
| `EMI-021` | 422 | A nota {0} já tem {1} cartas de correção, o limite da SEFAZ. | Invoice {0} already has {1} correction letters, the SEFAZ limit. |
| `EMI-022` | 404 | {0} ainda não tem certificado digital. | {0} has no digital certificate yet. |

## Emissão de NFS-e

| Código | HTTP | Mensagem (pt-BR) | Message (en) |
|---|---|---|---|
| `NFS-001` | 404 | NFS-e {0} não encontrada. | Service invoice {0} not found. |
| `NFS-002` | 422 | {0} ainda não tem os dados para emitir NFS-e. Preencha a série e o ambiente em Emissão. | {0} is not set up to issue NFS-e yet. Fill in the series and the environment under Issuing. |
| `NFS-003` | 404 | {0} ainda não tem os dados para emitir NFS-e. | {0} is not set up to issue NFS-e yet. |
| `NFS-004` | 404 | Serviço {0} não encontrado. | Service {0} not found. |
| `NFS-005` | 422 | NFS-e recusada: {0} - {1} | NFS-e refused: {0} - {1} |
| `NFS-006` | 422 | Cancelamento recusado: {0} - {1} | Cancellation refused: {0} - {1} |
| `NFS-007` | 422 | A NFS-e {0} não está autorizada ou já tem um cancelamento esperando resposta. | NFS-e {0} is not authorized or already has a cancellation awaiting a reply. |
| `NFS-008` | 422 | O código {0} não está na lista nacional. Escolha um da busca. | Code {0} is not on the national list. Pick one from the search. |
| `NFS-009` | 422 | O serviço {0} pede dados de obra, evento ou imóvel, que o Razão ainda não envia. Emita esta nota no portal nacional da NFS-e. | Service {0} requires construction, event or property details, which Razão does not send yet. Issue this invoice on the national NFS-e portal. |
| `NFS-010` | 422 | O cliente não pode ser a própria empresa. | The customer cannot be the company itself. |
| `NFS-011` | 422 | O serviço não pode ter sido prestado depois de hoje. Confira a data {0}. | The service cannot have been provided after today. Check the date {0}. |
| `NFS-012` | 422 | Desconto e retenções passam do valor do serviço. | Discount and withheld amounts exceed the service amount. |
| `NFS-013` | 422 | O MEI paga o ISS na guia mensal, e o cliente não pode reter. | A micro-entrepreneur (MEI) pays ISS in the monthly bill, so the customer cannot withhold it. |
| `NFS-014` | 422 | O número {0} da série {1} já foi usado. O último foi {2}. | Number {0} of series {1} has already been used. The last one was {2}. |
| `NFS-015` | 422 | O serviço {0} está sem a atividade do Simples Nacional. Escolha a atividade no cadastro do serviço. | Service {0} has no Simples Nacional activity. Pick the activity in the service record. |
| `NFS-016` | 422 | Esta NFS-e ainda não foi autorizada. O PDF existe depois da autorização. | This NFS-e has not been authorized yet. The PDF exists after authorization. |
| `NFS-017` | 409 | Já existe um serviço chamado {0}. | There is already a service called {0}. |

## Receita Federal

| Código | HTTP | Mensagem (pt-BR) | Message (en) |
|---|---|---|---|
| `REC-001` | 404 | {0} ainda não tem credencial da Receita. Cadastre em Receita Federal. | {0} has no tax authority credential yet. Add one under Receita Federal. |
| `REC-002` | 422 | A Receita recusou a credencial. Confira o client_id e o client_secret, ou gere outra credencial no portal da Receita. | The tax authority refused the credential. Check the client_id and client_secret, or create a new credential on the Receita Federal portal. |
| `REC-003` | 503 | A Receita não respondeu. Tente de novo em alguns minutos. | The tax authority did not answer. Try again in a few minutes. |
| `REC-004` | 422 | A Receita aceita {0} consultas de cada tipo por dia. A próxima libera à meia-noite. | The tax authority accepts {0} queries of each kind per day. The next one opens at midnight. |
| `REC-005` | 422 | A Receita libera dois acessos por hora para cada credencial. Tente de novo daqui a uma hora. | The tax authority allows two logins per hour for each credential. Try again in an hour. |
| `REC-006` | 422 | O DARF da CBS sai para meses a partir de {0} que já começaram. | CBS payment slips are available for months from {0} that have already started. |
| `REC-007` | 422 | A credencial foi removida antes de a Receita responder. | The credential was removed before the tax authority answered. |

## Equipe

| Código | HTTP | Mensagem (pt-BR) | Message (en) |
|---|---|---|---|
| `EQP-001` | 404 | Pessoa {0} não encontrada. | Person {0} not found. |
| `EQP-002` | 404 | Função {0} não encontrada. | Role {0} not found. |
| `EQP-003` | 409 | Já existe uma função chamada {0}. | There is already a role named {0}. |
| `EQP-004` | 409 | Há pessoas nesta função. Mude a função delas antes de apagar. | There are people in this role. Change their role before deleting it. |
| `EQP-005` | 422 | Você não pode mudar o próprio acesso. Peça a outro administrador. | You cannot change your own access. Ask another administrator. |
| `EQP-006` | 422 | Alguma das empresas escolhidas não existe neste escritório. | One of the selected companies does not exist in this firm. |
