/**
 * Emissão de NF-e (mercadoria, pela SEFAZ do estado) e de NFS-e (serviço, pelo sistema nacional) pelas
 * empresas-clientes do escritório.
 * <p>
 * O contador cadastra uma vez no escritório o que se repete: o <b>perfil de emissão</b> da NF-e (natureza da
 * operação, CFOP, ICMS, PIS, COFINS, IBS e CBS) e o <b>serviço</b> da NFS-e (código da lista nacional, NBS,
 * alíquota do ISS). Na emissão bastam o cliente e os itens, ou o cliente e o valor do serviço.
 * <p>
 * Fluxo: cálculo de CBS e IBS na calculadora da Receita (módulo fiscal), XML assinado, gravação da nota como
 * "aguardando", envio e, com a autorização, registro como documento de venda, o que dispara contabilização e
 * apuração. Resposta perdida é buscada depois pela fila de trabalho; a nota nunca é emitida duas vezes.
 */
@ApplicationModule(displayName = "Emissão de notas")
package dev.azbito.razao.invoicing;

import org.springframework.modulith.ApplicationModule;
