/**
 * Emissão de NF-e (modelo 55) pelas empresas-clientes do escritório.
 * <p>
 * O contador cadastra <b>perfis de emissão</b> uma vez no escritório (natureza da operação, CFOP,
 * ICMS/PIS/COFINS, CST/cClassTrib do IBS/CBS, frete, pagamento) e liga cada empresa a um perfil.
 * Na emissão, basta informar destinatário e itens: o resto vem do perfil.
 * <p>
 * Fluxo: cálculo de CBS/IBS na calculadora da Receita (módulo fiscal) → XML do leiaute 4.00 com o
 * grupo IBSCBS → assinatura XMLDSig → autorizador (SEFAZ) → nota registrada como documento de saída,
 * o que dispara contabilização e apuração.
 */
@ApplicationModule(displayName = "Emissão de NF-e")
package dev.azbito.razao.emissao;

import org.springframework.modulith.ApplicationModule;
