# ADR 0006: Emissão de NF-e com perfis de emissão

**Status:** aceito. Revisto em dezembro de 2026, quando a comunicação com a SEFAZ passou a existir.

## Contexto
Um escritório contábil emite notas para dezenas de empresas, e quase tudo numa NF-e se repete:
natureza da operação, CFOP, CST e alíquotas de ICMS/PIS/COFINS, CST e cClassTrib do IBS/CBS,
frete, forma de pagamento. Pedir isso a cada nota gera erro e retrabalho. Ao mesmo tempo, a
numeração precisa ser sequencial por empresa e série, o XML tem regras rígidas (schema, assinatura,
chave de acesso) e a resposta da SEFAZ pode se perder no caminho.

## Decisão
- **Três níveis de configuração.** *Perfil de emissão* no escritório (reutilizável, um pode ser o
  padrão), *dados da empresa* (IE, endereço, série, próximo número, ambiente, perfil próprio) e o
  *pedido* (destinatário e itens; CFOP, unidade e CST do item podem sobrescrever).
- **Módulo `invoicing` separado do `fiscal`.** O fiscal expõe `TaxDocumentService` (calcular sem gravar,
  registrar venda com o cálculo pronto). A nota autorizada em produção vira documento de venda na mesma
  transação, e `TaxDocumentRegistered` dispara contabilização e apuração. Nota de homologação não vira nada.
- **XML com a biblioteca padrão do Java.** DOM, `javax.xml.crypto` para XMLDSig (RSA-SHA1, C14N,
  como o MOC exige) e `javax.xml.validation` com os XSD oficiais. Java puro, testado sem Spring.
- **Gravar antes de enviar.** A nota nasce `PENDING`, já numerada e assinada, numa transação curta que
  trava a numeração da empresa. O envio acontece fora dela. Se a resposta não vem, a fila de trabalho
  consulta a SEFAZ pela chave até saber o que houve, e só reenvia se a nota não estiver lá.
- **Número de nota recusada é reaproveitado**, para não abrir buraco que exigiria inutilização.
- **SEFAZ como porta (`SefazGateway`).** `SoapSefaz` fala com o autorizador de cada estado, com TLS mútuo e o
  certificado A1 da própria empresa. `SimulatedSefaz` confere schema, assinatura e chave com os códigos
  oficiais e serve ao desenvolvimento e aos testes. `RAZAO_NFE_AUTHORIZER` escolhe.
- **O banco guarda o estado.** Gatilhos impedem mudar o conteúdo de uma nota e voltar uma autorizada para
  "aguardando" ou "recusada".

## Consequências
- O contador cadastra um perfil e emite informando só destinatário e itens.
- Uma nota pode ficar "aguardando" por minutos. A tela diz isso e se atualiza sozinha.
- Certificado e senha ficam cifrados no banco com `RAZAO_SECRETS_KEY`. Perder a chave obriga cada empresa a
  enviar o certificado de novo.
- Fora do escopo: ICMS-ST, IPI, Imposto Seletivo no XML, devolução, contingência, NFC-e.
