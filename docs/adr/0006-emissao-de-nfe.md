# ADR 0006: Emissão de NF-e com perfis de emissão

**Status:** aceito

## Contexto
Um escritório contábil emite notas para dezenas de empresas, e quase tudo numa NF-e se repete:
natureza da operação, CFOP, CST e alíquotas de ICMS/PIS/COFINS, CST e cClassTrib do IBS/CBS,
frete, forma de pagamento. Pedir isso a cada nota gera erro e retrabalho. Ao mesmo tempo, a
numeração da NF-e precisa ser sequencial e sem buracos por empresa e série, e o XML tem regras
rígidas (schema, assinatura XMLDSig, chave de acesso).

## Decisão
- **Três níveis de configuração.** *Perfil de emissão* no escritório (reutilizável, um pode ser o
  padrão), *configuração da empresa* (IE, endereço, série, próximo número, ambiente, perfil
  próprio) e o *pedido* (destinatário e itens; CFOP/unidade/CST do item podem sobrescrever).
  Resolução do perfil: pedido → empresa → padrão do escritório.
- **Módulo `emissao` separado do `fiscal`.** O fiscal expõe `ServicoFiscal` (calcular sem gravar,
  registrar saída com cálculo pronto). A nota autorizada vira documento de saída na mesma transação,
  e o evento `DocumentoFiscalRegistrado` (outbox) dispara contabilização e apuração como qualquer outra nota.
- **XML com a biblioteca padrão do Java.** DOM, `javax.xml.crypto` para XMLDSig (RSA-SHA1, C14N,
  enveloped, como o MOC exige) e `javax.xml.validation` com os XSD oficiais do pacote com o grupo
  IBSCBS. As classes de NF-e são Java puro, testadas sem Spring.
- **Numeração travada durante o envio.** `SELECT ... FOR UPDATE` na configuração da empresa,
  envio síncrono à SEFAZ, e só então o número avança. Rejeição faz rollback e o número continua
  livre. É uma exceção consciente à regra "nada de chamada externa dentro de transação": a trava
  é por empresa (emissões de empresas diferentes não esperam umas pelas outras) e a chamada à
  calculadora continua fora.
- **Autorizador como porta.** `AutorizadorNfe` tem hoje o adaptador `SefazSimulada`, que valida
  schema, assinatura, chave e algumas regras com os códigos oficiais (225, 297, 236, 502, 252, 703,
  208, 237) e devolve `nfeProc` com protocolo. O XML autorizado fica no banco, na mesma transação
  da nota.

## Consequências
- O contador cadastra um perfil e emite informando só destinatário e itens.
- Trocar a SEFAZ simulada pela real é um adaptador novo (SOAP `NFeAutorizacao4` com TLS mútuo usando
  o certificado A1), sem mexer no resto.
- Limitações conhecidas, deixadas para depois: cancelamento e carta de correção (eventos),
  inutilização de numeração, consulta de protocolo quando a resposta da SEFAZ se perde (timeout),
  DIFAL na venda interestadual para consumidor final não contribuinte, ICMS-ST, IPI, NFC-e e NFS-e,
  certificado A1 por empresa (hoje um por instalação, via Secret).
