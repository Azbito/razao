# ADR 0007: NFS-e pelo padrão nacional e conferência com a Receita

**Status:** aceito

## Contexto
Boa parte das empresas de um escritório presta serviço, e a nota delas é a NFS-e. Cada prefeitura tinha o seu
sistema; o padrão nacional junta os municípios que aderiram numa API só. E, a partir de 2027, a Receita monta
sozinha a apuração da CBS com as notas que recebe: o que estiver diferente do escritório vira cobrança ou
crédito perdido.

## Decisão
- **Só o emissor nacional.** Um adaptador (`HttpSefin`) atende todos os municípios que o usam. Prefeitura com
  sistema próprio fica de fora: cada uma seria uma integração, com regras diferentes.
- **O serviço é cadastrado uma vez no escritório**, a partir da lista nacional, que sugere NBS, local da
  operação e classificação da CBS e do IBS. É o equivalente do perfil de emissão da NF-e.
- **A declaração (DPS) é nossa; a nota é deles.** O Razão numera e assina a declaração; número, chave e valores
  da NFS-e vêm do sistema nacional. Vale o que ele calcular. O ISS previsto fica guardado, e a tela avisa quando
  o município cobrou outra alíquota.
- **Mesma mecânica da NF-e:** gravar antes de enviar, perguntar pela declaração quando a resposta se perde. Aqui
  o número da declaração recusada não volta, porque o sistema nacional não exige sequência sem buracos.
- **A competência do serviço define o mês**, e não a data de emissão.
- **Receita por fila.** A API da apuração assistida é assíncrona e tem cota diária. O pedido e o tíquete ficam em
  `scheduled_work`; a tela mostra o último extrato, com a hora dele.
- **O extrato confirma crédito, não apaga nota.** Crédito liberado pela Receita é confirmado sozinho; se ela
  reconhece menos, vale o valor dela. O que só existe de um lado aparece para o contador resolver.

## Consequências
- Um município que não aderiu recusa a nota com o código dele. A tela mostra a recusa.
- O extrato cobre só a CBS. O IBS acompanha a decisão da CBS até o Comitê Gestor publicar a API dele.
- Os três clientes (SEFAZ, emissor nacional e Receita) foram testados contra servidores que imitam a
  documentação. O ensaio com certificado e credencial de verdade ainda precisa ser feito.
